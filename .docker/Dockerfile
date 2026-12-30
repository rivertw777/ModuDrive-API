# AOT 캐시를 기록하면 기동이 빨라지지만 이미지마다 1~2분이 더 걸려 배포(deploy.yml)에서만 AOT=true로 켠다
FROM eclipse-temurin:25-jre-alpine AS aot
ARG JAR_FILE
ARG AOT=false
COPY ${JAR_FILE} /build/app.jar
# 캐시가 클래스패스에 묶여 있어 실행할 때와 같은 경로에 풀어 놓은 jar로 기록한다
RUN java -Djarmode=tools -jar /build/app.jar extract --destination /app
WORKDIR /app
# 학습 실행에는 DB, Redis, 브로커가 없어 접속하는 설정을 모두 끄며, 기본값 없는 설정을 추가하면 여기에도 넣어야 한다
# timestamp 컬럼이 KST를 담으므로 시간대를 바꾸면 안 되고, 캐시가 거부되지 않도록 학습과 실행이 같은 jvm.args를 읽는다
RUN printf -- "-XX:+UseCompactObjectHeaders\n-Duser.timezone=Asia/Seoul\n" > jvm.args && [ "$AOT" != true ] || { \
    CLIENT_URL=http://localhost MAIL_FROM=training@localhost MODUDRIVE_FILE_DEFAULT_QUOTA_BYTES=1 \
    REDIS_HOST=localhost REDIS_PORT=6379 REDIS_PASSWORD=training \
    STORAGE_BLOCK_SIZE=4194304 STORAGE_S3_BUCKET=training STORAGE_S3_REGION=ap-northeast-2 AWS_REGION=ap-northeast-2 \
    java @jvm.args -XX:AOTCacheOutput=app.aot -Dspring.context.exit=onRefresh -Dspring.profiles.active=demo \
      -Dspring.flyway.enabled=false -Dspring.sql.init.mode=never -Dspring.jpa.hibernate.ddl-auto=none \
      -Dspring.jpa.properties.hibernate.boot.allow_jdbc_metadata_access=false \
      -Dspring.jpa.database-platform=org.hibernate.dialect.PostgreSQLDialect \
      -Dspring.datasource.url=jdbc:postgresql://localhost:5432/training \
      -jar app.jar \
    && echo "-XX:AOTCache=app.aot" >> jvm.args; }

FROM eclipse-temurin:25-jre-alpine
# 베이스 이미지는 가끔만 다시 만들어져 그 뒤에 나온 Alpine 보안 패치가 빠져 있다
RUN apk upgrade --no-cache
# root로 실행하지 않아야 침해된 프로세스가 이미지의 파일을 바꾸지 못한다
RUN addgroup -S app && adduser -S -G app app
# 볼륨으로 선언하지 않으면 Fargate가 /tmp를 root 소유 0755로 마운트해 app 사용자가 쓰지 못한다
RUN chmod 1777 /tmp
VOLUME ["/tmp"]
USER app
EXPOSE 8080
COPY --from=aot /app /app
WORKDIR /app
ENTRYPOINT ["java", "@jvm.args", "-jar", "app.jar"]
