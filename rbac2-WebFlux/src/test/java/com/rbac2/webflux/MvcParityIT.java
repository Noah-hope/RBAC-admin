package com.rbac2.webflux;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rbac2.webflux.infrastructure.security.ProtectedData;
import com.rbac2.webflux.service.port.auth.TokenService;
import com.rbac2.webflux.service.port.auth.TokenService.VerifiedToken;
import java.io.IOException;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

/** 显式指定本机两个服务及同一枚有效令牌后执行，仅发出读请求。 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class MvcParityIT {
  @Autowired
  private TokenService tokens;
  @Autowired
  private ProtectedData protection;
  @Autowired
  private ObjectMapper json;
  @Autowired
  private ReactiveStringRedisTemplate redis;

  private static final List<String> VALID_PATHS = List.of(
      "/auth/me", "/auth/api-permissions", "/auth/api-permissions/createDepartment",
      "/auth/permissions/department:create", "/auth/api-permissions/unknown",
      "/auth/permissions/unknown");
  private static final Set<String> INVALID_PATHS =
      Set.of("/auth/permissions/invalid!", "/auth/api-permissions/" + "x".repeat(129));

  @Test
  @DisplayName("同一枚 MVC 令牌在两个运行中的工程返回相同状态及完整 JSON")
  void compareLiveServices() {
    String token = Objects.requireNonNull(System.getenv("RBAC_PARITY_TOKEN"), "需要隔离环境的 MVC 令牌");
    WebClient mvc = client("RBAC_PARITY_MVC_PORT", token);
    WebClient webflux = client("RBAC_PARITY_WEBFLUX_PORT", token);
    Flux<String> paths = Flux.concat(Flux.fromIterable(VALID_PATHS), Flux.fromIterable(INVALID_PATHS));
    StepVerifier.create(paths.concatMap(path -> compareResponse(mvc, webflux, path)))
        .expectNextCount(VALID_PATHS.size() + INVALID_PATHS.size())
        .expectComplete()
        .verify(Duration.ofSeconds(60));
  }

  private Mono<Boolean> compareResponse(WebClient mvc, WebClient webflux, String path) {
    int expected = INVALID_PATHS.contains(path) ? 400 : 200;
    return Mono.zip(read(mvc, path, expected), read(webflux, path, expected), JsonNode::equals)
        .switchIfEmpty(Mono.error(new AssertionError("缺少响应内容")))
        .doOnNext(match -> assertThat(match).as("双工程响应一致 %s", path).isTrue());
  }

  @Test
  @DisplayName("真实 Redis 中的身份密文匹配响应，双工程重复命中不重写密文")
  void sharedEncryptedCache() {
    String token = Objects.requireNonNull(System.getenv("RBAC_PARITY_TOKEN"), "需要隔离环境的 MVC 令牌");
    VerifiedToken claims = tokens.verify(token);
    WebClient mvc = client("RBAC_PARITY_MVC_PORT", token);
    WebClient webflux = client("RBAC_PARITY_WEBFLUX_PORT", token);
    Mono<String> key = identityCacheKey(claims);
    Mono<Boolean> hit = read(webflux, "/auth/me", 200)
        .flatMap(body -> key.flatMap(name -> checkSharedEntry(name, body, mvc, webflux)));

    StepVerifier.create(hit)
        .expectNext(true)
        .expectComplete()
        .verify(Duration.ofSeconds(30));
  }

  private Mono<String> identityCacheKey(VerifiedToken claims) {
    return Mono.zip(version("all"), version("user:" + claims.subject()),
        (global, user) -> "rbac:auth::" + claims.subject() + ":" + claims.audience() + ":"
            + global + ":" + user + ":getIdentityCurrentUser:[]");
  }

  /** 先校验初始密文，再依次请求两个工程，最后复查同一条记录。 */
  private Mono<Boolean> checkSharedEntry(String key, JsonNode body, WebClient mvc, WebClient webflux) {
    return redis.opsForValue().get(key)
        .doOnNext(encrypted -> assertThat(matches(encrypted, body)).isTrue())
        .flatMap(before -> read(mvc, "/auth/me", 200)
            .then(read(webflux, "/auth/me", 200))
            .then(unchangedAndValid(key, before)));
  }

  private Mono<Boolean> unchangedAndValid(String key, String before) {
    return Mono.zip(redis.opsForValue().get(key), redis.getExpire(key),
        (after, ttl) -> before.equals(after) && ttl.isPositive() && ttl.compareTo(Duration.ofMinutes(5)) <= 0);
  }

  private Mono<String> version(String scope) {
    return redis.opsForValue().get("rbac:auth:version:" + scope).defaultIfEmpty("null");
  }

  /** 仅比较解析结果，不向断言输出身份字段或缓存明文。 */
  private boolean matches(String encrypted, JsonNode body) {
    try {
      return body.equals(json.readTree(protection.decrypt(Base64.getDecoder().decode(encrypted))));
    } catch (IOException error) {
      throw new AssertionError("身份缓存不是合法 JSON");
    }
  }

  private WebClient client(String portVariable, String token) {
    int port = Integer.parseInt(Objects.requireNonNull(System.getenv(portVariable), portVariable));
    return WebClient.builder().baseUrl("http://127.0.0.1:" + port)
        .defaultHeaders(headers -> headers.setBearerAuth(token)).build();
  }

  /** 断言失败时不打印请求头和个人资料。 */
  private Mono<JsonNode> read(WebClient client, String path, int expected) {
    return client.get()
        .uri(path)
        .exchangeToMono(response -> {
          assertThat(response.statusCode().value()).as(path).isEqualTo(expected);
          return response.bodyToMono(JsonNode.class);
        });
  }
}
