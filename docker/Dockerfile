# アプリのイメージ（起動に必要なものをまとめたもの）の作り方
# プロジェクトの直下から使う。Dockerに渡すファイルは .dockerignore で決める

# 1. JDKの入ったイメージで、jarを作る
FROM eclipse-temurin:21-jdk AS build
WORKDIR /build
COPY pom.xml lombok.config mvnw ./
COPY .mvn .mvn
COPY src/main src/main
# テスト用のデータベースにつながらないため、テストは行わない。テストはCIと mvnw verify で行う
# 取得したライブラリはキャッシュに残し、コードを変えるたびに取得し直さないようにする
RUN --mount=type=cache,target=/root/.m2 sh mvnw --batch-mode package -DskipTests

# 2. JREだけが入ったイメージに、jarだけを入れる
FROM eclipse-temurin:21-jre
WORKDIR /app
# 管理者（root）ではない利用者で動かす
RUN useradd --system zenigraph
COPY --from=build /build/target/zenigraph-*.jar zenigraph.jar
USER zenigraph
ENTRYPOINT ["java", "-jar", "zenigraph.jar"]
