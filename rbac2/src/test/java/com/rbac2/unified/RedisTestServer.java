package com.rbac2.unified;

import com.rbac2.unified.infrastructure.cache.RedisAuthorizationCache;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PipedInputStream;
import java.io.PipedOutputStream;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import static java.nio.charset.StandardCharsets.UTF_8;

/** 测试用 Redis 协议端，覆盖读缓存所需的 GET 和带过期时间的 SET。 */
final class RedisTestServer implements RedisAuthorizationCache.Connector {
  private final Map<String, byte[]> values = new ConcurrentHashMap<>();
  private final AtomicInteger writes = new AtomicInteger();

  int writes() {
    return writes.get();
  }

  /** 用内存流传输真实 RESP 帧，使测试不依赖回环网络权限。 */
  @Override
  public RedisAuthorizationCache.Connection open(URI uri) throws IOException {
    PipedInputStream clientInput = new PipedInputStream(65536);
    PipedOutputStream serverOutput = new PipedOutputStream(clientInput);
    PipedInputStream serverInput = new PipedInputStream(65536);
    PipedOutputStream clientOutput = new PipedOutputStream(serverInput);
    Thread.startVirtualThread(() -> reply(serverInput, serverOutput));
    return new RedisAuthorizationCache.Connection() {
      @Override
      public InputStream input() {
        return clientInput;
      }

      @Override
      public OutputStream output() {
        return clientOutput;
      }

      @Override
      public void close() throws IOException {
        clientOutput.close();
        clientInput.close();
      }
    };
  }

  private void reply(InputStream request, OutputStream response) {
    try (BufferedInputStream input = new BufferedInputStream(request);
        BufferedOutputStream output = new BufferedOutputStream(response)) {
      int prefix;
      while ((prefix = input.read()) >= 0) {
        if (prefix != '*') {
          throw new IOException("Redis 命令需要数组帧。");
        }
        int size = Integer.parseInt(line(input));
        List<byte[]> arguments = new ArrayList<>();
        for (int index = 0; index < size; index++) {
          if (input.read() != '$') {
            throw new IOException("参数需要字符串帧。");
          }
          int length = Integer.parseInt(line(input));
          arguments.add(input.readNBytes(length));
          line(input);
        }
        String command = new String(arguments.getFirst(), UTF_8);
        String key = new String(arguments.get(1), UTF_8);
        if ("GET".equals(command)) {
          byte[] value = values.get(key);
          output.write((value == null ? "$-1\r\n" : "$" + value.length + "\r\n").getBytes(UTF_8));
          if (value != null) {
            output.write(value);
            output.write("\r\n".getBytes(UTF_8));
          }
        } else if ("SET".equals(command) && arguments.size() == 5
            && "EX".equals(new String(arguments.get(3), UTF_8))) {
          values.put(key, arguments.get(2));
          writes.incrementAndGet();
          output.write("+OK\r\n".getBytes(UTF_8));
        } else {
          output.write("-ERR unsupported command\r\n".getBytes(UTF_8));
        }
        output.flush();
      }
    } catch (IOException error) {
      throw new java.io.UncheckedIOException(error);
    }
  }

  private static String line(BufferedInputStream input) throws IOException {
    StringBuilder value = new StringBuilder();
    int next;
    while ((next = input.read()) >= 0) {
      if (next == '\r' && input.read() == '\n') {
        return value.toString();
      }
      value.append((char) next);
    }
    throw new EOFException();
  }

}
