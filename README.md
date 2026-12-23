# Smart Commerce Mall

基于 Mall Swarm 的全栈商城，包含消费者商城、运营后台和 Spring Cloud 微服务。智能导购接入消费者端，支持基于商城商品数据的多轮推荐。

| 目录 | 内容 |
| --- | --- |
| `backend/` | Spring Cloud 后端，包括 API 网关、认证、商城、运营和 Elasticsearch 搜索 |
| `storefront/` | Vue 与 uni-app 消费者商城 |
| `admin-web/` | Vue 与 Element UI 运营后台 |

商城 API 通过 `mall-gateway` 路由。消费者请求进入 `mall-portal`，运营请求进入 `mall-admin`。消费者导购从 `mall-portal` 调用 `mall-search` 获取搜索候选商品，并通过 MySQL 核对商品状态和价格。

## 本地运行

1. 使用 JDK 17 和 Maven，并按 [后端文档](backend/README.md) 准备 Nacos、MySQL、Redis、RabbitMQ、MongoDB 和 Elasticsearch。启动网关、认证、商城、运营和搜索服务，并导入搜索索引。
2. 使用 Node.js 22.12 或更高的 22.x 版本。分别在两个前端目录执行 `npm ci`。在 `storefront` 执行 `npm run dev:h5`，在 `admin-web` 执行 `npm run dev -- --port 5174`。前端默认连接本机 8201 端口的网关，部署到其他环境时用对应的 Vite 环境变量覆盖地址。
3. 在 `mall-portal` 进程环境中设置 `MALL_SHOPPING_AGENT_ENABLED=true` 和 `OPENAI_API_KEY`，重启用户端服务。消费者登录后，从商城首页进入「智能导购」。接口调用示例见 [智能导购配置](backend/README.md#智能导购)。

### 本机开发依赖

已有服务占用相同端口时可直接复用。在新环境中，从仓库根目录运行以下命令启动 Redis、Nacos 和带 IK 中文分词的 Elasticsearch。需要支持 ADD 校验和的 Docker BuildKit。

```sh
docker compose -f backend/document/docker/compose.local.yaml up -d --build
```

单独准备 MySQL、RabbitMQ 和 MongoDB。导入商城基础库后执行秒杀表迁移，在 RabbitMQ 创建 /mall 虚拟主机并授予应用账号访问权限。核对 backend/config 下各服务的开发连接参数，将各份 *-dev.yaml 以原文件名作为 Data ID 发布至 Nacos 的 public 命名空间、DEFAULT_GROUP 分组。启动后端后向 http://127.0.0.1:8081/esProduct/importAll 发送 POST 请求导入商品。

启动 mall-portal 前设置以下环境变量。密钥仅在本机进程或 IDE 运行配置中提供。

| 变量 | 本地开发值 |
| --- | --- |
| MALL_FLASH_SALE_ENABLED | true，完成迁移后开启 |
| MALL_SHOPPING_AGENT_ENABLED | true |
| MALL_SHOPPING_AGENT_BASE_URL | 百炼业务空间的兼容模式地址，以 /compatible-mode 结尾，客户端自动追加 /v1/chat/completions |
| MALL_SHOPPING_AGENT_MODEL | qwen4-max，需在该空间开通 |
| MALL_SHOPPING_AGENT_API_KEY | 该业务空间的 API Key，也可使用 OPENAI_API_KEY |

## 限时秒杀

1. 在后端 MySQL 库执行 [秒杀表迁移](backend/document/sql/flash-sale.sql)，在消费者后端设置 `MALL_FLASH_SALE_ENABLED=true`，启动 Redis 和 RabbitMQ。
2. 在运营后台创建当前日期有效的限时购活动，启用当前时段，配置上架商品、秒杀价和活动库存。每位会员对同一活动商品只能成功创建一笔订单，即使该订单后来关单。修改活动库存时请创建新的活动商品关系，库存会在首次抢购时初始化。
3. 会员通过商城首页秒杀专区选择规格和地址。前端向 `POST /mall-portal/flash-sale/orders` 提交 `relationId`、`skuId` 和 `addressId`，再通过 `GET /mall-portal/flash-sale/orders/{requestId}` 查询结果。

Redis Lua 原子预扣活动库存并写入待投递记录。定时任务向 RabbitMQ 投递，未获得终态的请求每 30 秒重新分批投递。消费者以请求记录和唯一索引去重，将活动库存、SKU 锁定及订单写入同一个 MySQL 事务。拒单释放预扣，关单释放库存并通过补偿任务同步 Redis。Redis 应启用 AOF 并避免淘汰秒杀键，待投递记录依靠该持久化恢复。超过 15 分钟尚未创建订单的请求在恢复消费后拒单补偿。

## 上游项目

后端来源为 [mall-swarm](https://github.com/macrozheng/mall-swarm)，消费者前端来源为 [mall-app-web](https://github.com/macrozheng/mall-app-web)，运营前端来源为 [mall-admin-web](https://github.com/macrozheng/mall-admin-web)。各项目的许可证保留在对应目录。
