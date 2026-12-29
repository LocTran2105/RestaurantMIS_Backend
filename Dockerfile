FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src src
# Test đã chạy ở bước trước trong CI
RUN mvn -B -q package -DskipTests

FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /build/target/*.war app.war
# Ảnh món có sẵn trong repo. Ảnh mới được tải lên Cloudinary nên container không cần lưu dữ liệu
COPY uploads uploads
USER 1000
EXPOSE 8080
# Phải là giờ Việt Nam: giờ đặt bàn và thống kê theo ngày lấy theo múi giờ của JVM
ENTRYPOINT ["java", "-Duser.timezone=Asia/Ho_Chi_Minh", "-Xmx512m", "-jar", "app.war"]
