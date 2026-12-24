# 呱呱同城网

Spring Boot 3、Vue 3、MySQL 微服务项目，包含目录服务和订单服务，接入 Nacos、Feign、Ribbon 轮询及 Redis 分布式锁。

## 启动

准备 JDK 17、Maven、MySQL 8、Nacos 和 Redis。默认使用 MySQL root/123456、Nacos localhost:8848、Redis localhost:6379。配置项见各服务的 application.properties。

在根目录分别运行 `mvn -pl catalog-service spring-boot:run` 和 `mvn -pl order-service spring-boot:run`，访问 http://localhost:8106 。Nacos 需要能注册并发现两个服务。

详见 [设计文档](设计文档.md) 与 [操作说明](操作说明.md)。
