ARG JAVA_IMAGE=eclipse-temurin:21-jre-alpine
FROM ${JAVA_IMAGE}
WORKDIR /app
COPY target/rbac2-WebFlux-*.jar app.jar
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=60"
USER 10001:10001
EXPOSE 8081
# 两个工程均要求 /auth/me 携带令牌。匿名请求应返回 401。
HEALTHCHECK --interval=30s --timeout=5s --start-period=90s --retries=3 \
    CMD wget -S -O /dev/null http://127.0.0.1:8081/auth/me 2>&1 | grep -q 'HTTP/1.[01] 401'
ENTRYPOINT ["java", "-jar", "app.jar"]
