# mall-swarm

<p>
  <a href="#公众号"><img src="http://macro-oss.oss-cn-shenzhen.aliyuncs.com/mall/badge/%E5%85%AC%E4%BC%97%E5%8F%B7-macrozheng-blue.svg" alt="公众号"></a>
  <a href="#公众号"><img src="http://macro-oss.oss-cn-shenzhen.aliyuncs.com/mall/badge/%E4%BA%A4%E6%B5%81-%E5%BE%AE%E4%BF%A1%E7%BE%A4-2BA245.svg" alt="交流"></a>
  <a href="https://github.com/macrozheng/mall-learning"><img src="http://macro-oss.oss-cn-shenzhen.aliyuncs.com/mall/badge/%E5%AD%A6%E4%B9%A0%E6%95%99%E7%A8%8B-mall--learning-green.svg" alt="学习教程"></a>
  <a href="https://github.com/macrozheng/mall"><img src="http://macro-oss.oss-cn-shenzhen.aliyuncs.com/mall/badge/%E5%90%8E%E5%8F%B0%E9%A1%B9%E7%9B%AE-mall-blue.svg" alt="后台项目"></a>
  <a href="https://github.com/macrozheng/mall-admin-web"><img src="http://macro-oss.oss-cn-shenzhen.aliyuncs.com/mall/badge/%E5%89%8D%E7%AB%AF%E9%A1%B9%E7%9B%AE-mall--admin--web-green.svg" alt="前端项目"></a>
  <a href="https://github.com/macrozheng/mall-app-web"><img src="https://macro-oss.oss-cn-shenzhen.aliyuncs.com/mall/badge/%E5%89%8D%E5%8F%B0%E5%95%86%E5%9F%8E%E9%A1%B9%E7%9B%AE-mall--app--web-green.svg" alt="前台商城项目"></a>
  <a href="https://gitee.com/macrozheng/mall-swarm"><img src="http://macro-oss.oss-cn-shenzhen.aliyuncs.com/mall/badge/%E7%A0%81%E4%BA%91-%E9%A1%B9%E7%9B%AE%E5%9C%B0%E5%9D%80-orange.svg" alt="码云"></a>
</p>

## 友情提示

> 1. **快速体验项目**：[在线访问地址](https://cloud.macrozheng.com/admin/index.html) 。
> 2. **全套学习教程**：[《mall-swarm微服务学习教程》](https://cloud.macrozheng.com) 。
> 3. **视频教程**：[《mall-swarm视频教程》](https://cloud.macrozheng.com/video/) 。
> 4. **Spring Cloud全套教程**：[《SpringCloud学习教程》](https://github.com/macrozheng/springcloud-learning) 。
> 5. **分支说明**：`master`分支基于Spring Cloud 2025+Spring Boot 3.5，`dev-v2`分支基于Spring Cloud 2021+Spring Boot 2.7。

## 项目简介

`mall-swarm`是一套微服务商城系统，采用了 Spring Cloud 2025 & Alibaba、Spring Boot 3.5、Sa-Token、MyBatis、Elasticsearch、Docker、Kubernetes等核心技术，同时提供了基于Vue的管理后台方便快速搭建系统。`mall-swarm`在电商业务的基础集成了注册中心、配置中心、监控中心、网关等系统功能。文档齐全，附带全套Spring Cloud教程。

## 智能导购

导购接口位于 `mall-portal`，需要使用商城会员令牌。启动网关、商城、搜索服务及对应基础设施，并将商品导入 Elasticsearch 后，在 `mall-portal` 进程中设置 `MALL_SHOPPING_AGENT_ENABLED=true` 和 `OPENAI_API_KEY`。可通过 `MALL_SHOPPING_AGENT_BASE_URL` 和 `MALL_SHOPPING_AGENT_MODEL` 选择兼容 Chat Completions 工具调用的模型。`BASE_URL` 填服务根地址，默认请求路径为 `/v1/chat/completions`。

从网关调用 `POST /mall-portal/shopping-agent/chat`，请求头使用 `Authorization: Bearer <会员令牌>`。

```json
{
  "message": "请推荐 300 元以内的蓝牙耳机"
}
```

返回 `data.answer` 和最多 6 张商品卡片 `data.products`。默认按登录会员在 Redis 保存最近 6 轮对话和商品卡片编号，最后一次成功回复 30 分钟后过期。模型可根据查询结果继续调用商品检索、详情、对比、规格库存和活动券工具，每轮最多 8 次。活动券仅表示商品关联的优惠信息，实际可用性以结算为准。兼容旧客户端，显式传入 `history` 时跳过 Redis 读写，客户端可在 `history` 中按顺序传入最多 6 组已完成的 `{"message": "...", "reply": "..."}`，`message` 字段传本轮问题。模型只提供导购解释，商品卡片从业务查询结果生成。搜索工具检查 Elasticsearch 返回的前 30 个候选商品，再用 MySQL 核对上架状态和预算。对话内容会发送给配置的模型服务，导购控制器避开商城通用的请求和响应正文日志。

## 项目演示

### 后台管理系统

前端项目`mall-admin-web`地址：https://github.com/macrozheng/mall-admin-web

项目演示地址： [https://www.macrozheng.com/admin/index.html](https://www.macrozheng.com/admin/index.html)

![后台管理系统功能演示](./document/resource/mall_admin_show.png)

### 前台商城系统

前端项目`mall-app-web`地址：https://github.com/macrozheng/mall-app-web

项目演示地址（将浏览器切换为手机模式效果更佳）：[https://www.macrozheng.com/app/](https://www.macrozheng.com/app/)

![前台商城系统功能演示](./document/resource/re_mall_app_show.jpg)

## 项目架构

### 系统架构

![系统架构图](./document/resource/mall_micro_service_arch.jpg)

### 业务架构

![业务架构图](./document/resource/re_mall_business_arch.jpg)

### 组织结构

``` lua
mall
├── mall-common -- 工具类及通用代码模块
├── mall-mbg -- MyBatisGenerator生成的数据库操作代码模块
├── mall-auth -- 基于Spring Security Oauth2的统一的认证中心
├── mall-gateway -- 基于Spring Cloud Gateway的微服务API网关服务
├── mall-monitor -- 基于Spring Boot Admin的微服务监控中心
├── mall-admin -- 后台管理系统服务
├── mall-search -- 基于Elasticsearch的商品搜索系统服务
├── mall-portal -- 移动端商城系统服务
├── mall-demo -- 微服务远程调用测试服务
└── config -- 配置中心存储的配置
```

## 技术选型

### 后端技术

| 技术                   | 说明                 | 官网                                                 |
| ---------------------- | -------------------- | ---------------------------------------------------- |
| Spring Cloud           | 微服务框架           | https://spring.io/projects/spring-cloud              |
| Spring Cloud Alibaba   | 微服务框架           | https://github.com/alibaba/spring-cloud-alibaba      |
| Spring Boot            | 容器+MVC框架         | https://spring.io/projects/spring-boot               |
| Sa-Token               | 认证和授权框架       | https://github.com/dromara/Sa-Token                   |
| MyBatis                | ORM框架              | http://www.mybatis.org/mybatis-3/zh/index.html       |
| MyBatisGenerator       | 数据层代码生成       | http://www.mybatis.org/generator/index.html          |
| PageHelper             | MyBatis物理分页插件  | http://git.oschina.net/free/Mybatis_PageHelper       |
| Knife4j                | 文档生产工具         | https://github.com/xiaoymin/swagger-bootstrap-ui     |
| Elasticsearch          | 搜索引擎             | https://github.com/elastic/elasticsearch             |
| RabbitMq               | 消息队列             | https://www.rabbitmq.com/                            |
| Redis                  | 分布式缓存           | https://redis.io/                                    |
| MongoDb                | NoSql数据库          | https://www.mongodb.com/                             |
| Docker                 | 应用容器引擎         | https://www.docker.com/                              |
| Druid                  | 数据库连接池         | https://github.com/alibaba/druid                     |
| OSS                    | 对象存储             | https://github.com/aliyun/aliyun-oss-java-sdk        |
| MinIO                  | 对象存储             | https://github.com/minio/minio                       |
| LogStash               | 日志收集             | https://github.com/logstash/logstash-logback-encoder |
| Lombok                 | 简化对象封装工具     | https://github.com/rzwitserloot/lombok               |
| Seata                  | 全局事务管理框架     | https://github.com/seata/seata                       |
| Portainer              | 可视化Docker容器管理 | https://github.com/portainer/portainer               |
| Jenkins                | 自动化部署工具       | https://github.com/jenkinsci/jenkins                 |
| Kubernetes             | 应用容器管理平台     | https://kubernetes.io/                               |

### 前端技术

| 技术       | 说明                  | 官网                           |
| ---------- | --------------------- | ------------------------------ |
| Vue        | 前端框架              | https://vuejs.org/             |
| Vue-router | 路由框架              | https://router.vuejs.org/      |
| Vuex       | 全局状态管理框架      | https://vuex.vuejs.org/        |
| Element    | 前端UI框架            | https://element.eleme.io/      |
| Axios      | 前端HTTP框架          | https://github.com/axios/axios |
| v-charts   | 基于Echarts的图表框架 | https://v-charts.js.org/       |

### 移动端技术

| 技术         | 说明             | 官网                                    |
| ------------ | ---------------- | --------------------------------------- |
| Vue          | 核心前端框架     | https://vuejs.org                       |
| Vuex         | 全局状态管理框架 | https://vuex.vuejs.org                  |
| uni-app      | 移动端前端框架   | https://uniapp.dcloud.io                |
| mix-mall     | 电商项目模板     | https://ext.dcloud.net.cn/plugin?id=200 |
| luch-request | HTTP请求框架     | https://github.com/lei-mu/luch-request  |

## 环境搭建

### 开发环境

| 工具          | 版本号 | 下载                                                         |
| ------------- | ------ | ------------------------------------------------------------ |
| JDK           | 17     | https://www.oracle.com/cn/java/technologies/downloads/#java17 |
| Mysql         | 5.7    | https://www.mysql.com/                                       |
| Redis         | 7.0    | https://redis.io/download                                    |
| Elasticsearch | 7.17.3 | https://www.elastic.co/cn/downloads/elasticsearch            |
| Kibana        | 7.17.3 | https://www.elastic.co/cn/downloads/kibana                   |
| Logstash      | 7.17.3 | https://www.elastic.co/cn/downloads/logstash                 |
| MongoDb       | 5.0    | https://www.mongodb.com/download-center                      |
| RabbitMq      | 3.10.5 | http://www.rabbitmq.com/download.html                        |
| nginx         | 1.22   | http://nginx.org/en/download.html                            |

### 搭建步骤

- Windows环境搭建请参考：[mall-swarm项目后端开发环境搭建](https://cloud.macrozheng.com/start/mall_swarm_deploy_windows.html);
- `mall-admin-web`项目的安装及部署请参考：[mall-swarm前端开发环境搭建](https://cloud.macrozheng.com/start/mall_swarm_deploy_windows_web.html);

## 运行效果展示

- 查看注册中心注册服务信息，访问地址：http://192.168.3.101:8848/nacos/

![](./document/resource/re_mall_swarm_run_01.png)

- 监控中心应用信息，访问地址：http://192.168.3.101:8101

![](./document/resource/re_mall_swarm_run_02.png)

![](./document/resource/re_mall_swarm_run_03.png)

- API文档信息，访问地址：http://192.168.3.101:8201

![](./document/resource/re_mall_swarm_run_04.png)

- 日志收集系统信息，访问地址：http://192.168.3.101:5601

![](./document/resource/re_mall_swarm_run_05.png)

- 使用Kubernetes部署后项目运行状态，访问地址：http://192.168.3.101:30880

![](document/resource/re_mall_swarm_run_06.png)

![](document/resource/re_mall_swarm_run_07.png)

## 公众号

加微信群交流，关注公众号「**macrozheng**」，回复「**加群**」即可。

![公众号图片](http://macro-oss.oss-cn-shenzhen.aliyuncs.com/mall/banner/qrcode_for_macrozheng_258.jpg)

## 许可证

[Apache License 2.0](https://github.com/macrozheng/mall-swarm/blob/master/LICENSE)

Copyright (c) 2018-2026 macrozheng

## 导购试算、确认与评测

quoteSku 按单个 SKU 和数量计算促销与一张已领可用券的优惠，不含运费、积分及其他购物车商品。明确提出加购后，页面显示待确认卡片。只有点击确认才会请求 POST /mall-portal/shopping-agent/cart/confirm/{token}。令牌绑定登录会员，5 分钟有效，确认时一次性消费并复核价格和库存。失效或失败后请先检查购物车，再重新询价。

chat 返回 traceId、steps 和 proposals。按 traceId 检索 mall-portal 日志可查看总耗时与各工具的顺序、耗时和执行状态。工具成功仅表示执行无异常。

在本机网关和模型服务运行时，设置 MALL_EVAL_TOKEN 为测试会员令牌（不含 Bearer），MALL_EVAL_SKU 为有库存的 SKU 编号，从仓库根目录执行 python backend/document/evaluate_agent.py。需要有万元以内的手机测试商品。三条用例会消耗模型额度，使用独立空历史，不确认加购。失败时退出码为 1。

## 导购知识库、MCP 与组合推荐

在仓库根目录设置 MALL_SHOPPING_AGENT_BASE_URL（百炼业务空间地址，以 /compatible-mode 结束）、MALL_SHOPPING_AGENT_API_KEY 和 MALL_SHOPPING_AGENT_ENABLED=true。启用 text-embedding-v4 和 qwen3-rerank，启动带 IK 的 Elasticsearch 7.17.3。MALL_KNOWLEDGE_ES 默认指向本机 9200。

执行 `python backend/document/index_knowledge.py backend/document/knowledge` 导入示例。仅导入允许发给模型的 Markdown 和 UTF-8 文本文档。每次全量创建新索引，完成后切换 mall-shopping-knowledge 别名，旧索引留作回滚。查询使用 BM25、512 维余弦检索和 RRF 融合，再对最多 10 个片段重排，返回最多 3 个带文件名与段号的片段。向量脚本全量扫描适用于小型知识库。

MCP 服务与客户端同驻 mall-portal，使用无状态 HTTP /mcp。客户端首次调用时发现商品详情、规格库存、商品活动券三项只读工具。默认每次启动生成内部令牌，如需本机其他客户端调用，设置 MALL_MCP_TOKEN 并通过 X-Mall-Mcp 请求头传入。会员试算、确认操作由商城直接处理。

组合推荐由模型提取 2 到 4 个品类和总预算，Alibaba Graph 组织拆分、并行检索、预算校验。每类最多取 6 个标题匹配的候选，按标价选择总价最低的不同商品组合。购买时仍需逐件选规格并确认，组合标价不含优惠及运费。

商城示例商品库、指南和会员令牌就绪后，执行 `python backend/document/evaluate_agent.py --extended` 检查 6 个场景。扩展用例依赖商品 37、手机和电视。H5 页面经 POST /shopping-agent/chat/stream 接收 delta、done、error 事件，同步接口继续可用。
