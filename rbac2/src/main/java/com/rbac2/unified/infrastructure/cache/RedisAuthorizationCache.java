package com.rbac2.unified.infrastructure.cache;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.time.Duration;
import java.util.concurrent.Callable;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import org.springframework.cache.support.AbstractValueAdaptingCache;
import org.springframework.dao.DataAccessResourceFailureException;
import static java.nio.charset.StandardCharsets.UTF_8;

/** Spring Cache 适配器。权限快照只用 Redis GET、SET EX 和 DEL。 */
public final class RedisAuthorizationCache extends AbstractValueAdaptingCache {
  private static final int MAX_VALUE_SIZE = 1_048_576;
  private static final int IO_TIMEOUT_MS = 2000;
  private final URI uri;
  private final String prefix;
  private final String ttl;
  private final Connector connector;

  /** Redis 传输连接，协议由缓存层读写。 */
  @FunctionalInterface
  public interface Connector {
    Connection open(URI uri) throws IOException;
  }

  /** 一次 Redis 命令使用的双向连接。 */
  public interface Connection extends AutoCloseable {
    InputStream input() throws IOException;
    OutputStream output() throws IOException;
    @Override
    void close() throws IOException;
  }

  /** 缓存命名空间独立于其他应用，过期时间用于清理旧授权快照。 */
  public RedisAuthorizationCache(URI uri, String prefix, Duration ttl, Connector connector) {
    super(false);
    if (uri.getHost() == null || !("redis".equals(uri.getScheme()) || "rediss".equals(uri.getScheme()))) {
      throw new IllegalArgumentException("Redis 地址应使用 redis:// 或 rediss://。");
    }
    this.uri = uri;
    this.prefix = prefix;
    this.ttl = Long.toString(ttl.toSeconds());
    this.connector = connector == null ? RedisAuthorizationCache::openSocket : connector;
  }

  @Override
  public String getName() {
    return "rbac2Authorization";
  }

  @Override
  public Object getNativeCache() {
    return this;
  }

  @Override
  protected Object lookup(Object key) {
    return execute("GET", prefix + key);
  }

  @Override
  public <T> T get(Object key, Callable<T> loader) {
    ValueWrapper value = get(key);
    if (value != null) {
      @SuppressWarnings("unchecked")
      T cached = (T) value.get();
      return cached;
    }
    T fresh;
    try {
      fresh = loader.call();
    } catch (Exception failure) {
      throw new ValueRetrievalException(key, loader, failure);
    }
    put(key, fresh);
    return fresh;
  }

  @Override
  public void put(Object key, Object value) {
    execute("SET", prefix + key, (String) value, "EX", ttl);
  }

  @Override
  public void evict(Object key) {
    execute("DEL", prefix + key);
  }

  @Override
  public void clear() {
    throw new UnsupportedOperationException("授权快照用事务版本换代，旧键由 Redis 自动过期。");
  }

  /** 保持 Redis 访问范围限于当前连接和缓存命名空间。 */
  private String execute(String... arguments) {
    try (Connection connection = connector.open(uri);
        BufferedInputStream input = new BufferedInputStream(connection.input());
        BufferedOutputStream output = new BufferedOutputStream(connection.output())) {
        String auth = uri.getUserInfo();
        if (auth != null) {
          int separator = auth.indexOf(':');
          if (separator < 1) {
            command(input, output, "AUTH", separator < 0 ? auth : auth.substring(1));
          } else {
            command(input, output, "AUTH", auth.substring(0, separator), auth.substring(separator + 1));
          }
        }
        String path = uri.getPath();
        if (path != null && path.length() > 1) {
          command(input, output, "SELECT", path.substring(1));
        }
        return command(input, output, arguments);
    } catch (IOException error) {
      throw new DataAccessResourceFailureException("Redis 授权缓存暂不可用。", error);
    }
  }

  /** 生产连接受连接与读取超时约束，TLS 模式同时验证服务器名称。 */
  private static Connection openSocket(URI uri) throws IOException {
    Socket socket = "redis".equals(uri.getScheme())
        ? new Socket() : SSLSocketFactory.getDefault().createSocket();
    if (socket instanceof SSLSocket tls) {
      SSLParameters parameters = tls.getSSLParameters();
      parameters.setEndpointIdentificationAlgorithm("HTTPS");
      tls.setSSLParameters(parameters);
    }
    try {
      int port = uri.getPort() == -1 ? 6379 : uri.getPort();
      socket.connect(new InetSocketAddress(uri.getHost(), port), IO_TIMEOUT_MS);
      socket.setSoTimeout(IO_TIMEOUT_MS);
      return new Connection() {
        @Override
        public InputStream input() throws IOException {
          return socket.getInputStream();
        }

        @Override
        public OutputStream output() throws IOException {
          return socket.getOutputStream();
        }

        @Override
        public void close() throws IOException {
          socket.close();
        }
      };
    } catch (IOException failure) {
      socket.close();
      throw failure;
    }
  }

  private String command(BufferedInputStream input, BufferedOutputStream output, String... arguments)
      throws IOException {
    output.write(("*" + arguments.length + "\r\n").getBytes(UTF_8));
    for (String argument : arguments) {
      byte[] bytes = argument.getBytes(UTF_8);
      output.write(("$" + bytes.length + "\r\n").getBytes(UTF_8));
      output.write(bytes);
      output.write("\r\n".getBytes(UTF_8));
    }
    output.flush();
    int type = input.read();
    String header = line(input);
    if (type == '+' || type == ':') {
      return header;
    }
    if (type != '$') {
      throw new IOException("Redis 未返回预期的缓存响应。");
    }
    int length;
    try {
      length = Integer.parseInt(header);
    } catch (NumberFormatException invalid) {
      throw new IOException("Redis 响应长度无效。", invalid);
    }
    if (length == -1) {
      return null;
    }
    if (length < 0 || length > MAX_VALUE_SIZE) {
      throw new IOException("Redis 响应超出缓存长度范围。");
    }
    byte[] result = input.readNBytes(length);
    if (result.length != length || !line(input).isEmpty()) {
      throw new EOFException("Redis 响应不完整。");
    }
    return new String(result, UTF_8);
  }

  private String line(BufferedInputStream input) throws IOException {
    StringBuilder value = new StringBuilder();
    int next;
    while (value.length() <= 1024 && (next = input.read()) >= 0) {
      if (next == '\r' && input.read() == '\n') {
        return value.toString();
      }
      value.append((char) next);
    }
    throw new EOFException("Redis 响应头不完整。");
  }
}
