# 部署与中间件配置

本文按 2026-10-23 的当前源码整理，适用于现有项目，不要求调整业务架构。模块的详细参数见 [README.md](README.md)。示例采用 Linux 单机、JAR 运行和 Nginx 静态站点；多机或容器部署时替换为各进程实际可达的地址。

本文给出的是配置方案和人工操作步骤，未执行安装、数据库导入、构建或服务启动。中间件服务端版本没有在仓库锁定的，下面只列源码要求，不代表已经完成对应版本的运行兼容测试。

## 1. 当前项目架构

```mermaid
flowchart TD
    Browser[浏览器] --> Nginx[Nginx：HTTPS、Vue 静态文件]
    Nginx -->|/api/，移除 /api| Gateway[poria-gateway :9999]
    Gateway -->|/auth/**| Auth[poria-auth :3000]
    Gateway -->|/upms/**| UPMS[poria-upms-biz :4000]
    Gateway -->|/base/**| Base[poria-base-biz :8009]
    Gateway -->|/message/**| Message[poria-message-biz :8007]
    Auth -->|读取用户和 OAuth 客户端| UPMS
    Auth --> Redis[(Redis：令牌、缓存、路由、锁)]
    Gateway --> Redis
    UPMS --> Redis
    Base --> Redis
    Message --> Redis
    UPMS --> DB1[(MySQL：poria_upms)]
    Base --> DB2[(MySQL：poria_base)]
    Message --> DB3[(MySQL：poria_message)]
    Base --> OSS[S3 兼容对象存储]
    Message -. 按功能启用 .-> Kafka[Kafka]
    Admin[XXL-Job Admin] -. 调度 .-> Job[poria-job :5002，执行器建议 :9998]
    Job -. 注册和回调 .-> Admin
```

后端使用 Maven 多模块，Spring Boot 3.5.9、Spring Cloud 2025.0.2、Java 21；前端为 Vue 3.5.26、Vite 6.4.1、Element Plus。`*-api` 和 `poria-common-*` 为依赖库，不单独部署。

当前服务通过 HTTP URL 直接调用，网关路由由 UPMS 数据库同步到 Redis。基础部署不需要 Nacos、Eureka、ZooKeeper、RabbitMQ、Elasticsearch、Doris 或 Seata。

### 部署范围

| 目标 | 应用 | 中间件 |
|---|---|---|
| 账号密码登录、用户权限管理 | Vue、gateway、auth、upms-biz | MySQL、Redis、静态站点服务 |
| 文件、Banner、活动、版本 | 增加 base-biz | 增加对象存储 |
| 站内信、公告、待办 | 增加 message-biz | MySQL、Redis；这些功能不要求先接入 Kafka 或腾讯 IM |
| 腾讯 IM 回调、Kafka 业务投递 | message-biz 及实际使用生产者的服务 | 增加 Kafka；消费处理需另外核对实现 |
| 定时任务 | job、独立 XXL-Job Admin | Admin 数据库；实际任务方法需补齐 |

### 运行与版本要求

| 组件 | 当前源码约束 |
|---|---|
| Java | 后端编译和运行使用 JDK 21 |
| Maven | 使用能够运行当前插件的 Maven 3.9.x，先在构建机验证；仓库没有 Maven Wrapper |
| Node.js | 按锁文件中的引擎约束，可选 Node 22.13.0 及以上的 22.x；ESLint 10 要求 `^20.19.0 \|\| ^22.13.0 \|\| >=24` |
| MySQL | 现有初始化 SQL 明确要求 MySQL 8.0+；base 使用 `utf8mb4_0900_ai_ci`，不能直接用 MySQL 5.7 或 MariaDB 替代 |
| Redis | 服务端未锁版本；本方案要求单节点、密码认证、DB 0、支持 Hash / TTL / Pub/Sub / Lua |
| Nginx | 未锁版本，需支持 HTTPS、反向代理和静态页面回退 |
| 对象存储 | 普通上传及预签名链接使用 AWS S3 SDK 1.12.261；阿里云表单签名接口另用 OSS SDK |
| Kafka | 服务端未锁版本；`spring-kafka` 随 Spring Boot BOM 管理，选定 Broker 后验证生产者和认证协议 |
| XXL-Job | 当前 `xxl-job-core` 为 2.3.1，Admin 按 2.3.1 配套准备并验证 |

这里的版本用于说明项目约束；服务端具体补丁版本、安装包和镜像标签应在部署前固定。

## 2. 端口和目录

| 组件 | 单机示例端口 | 访问范围 |
|---|---|---|
| Nginx | 443；80 用于跳转 HTTPS | 浏览器入口 |
| gateway | 9999 | Nginx 到网关 |
| auth / upms-biz | 3000 / 4000 | 网关、服务内部调用 |
| base-biz / message-biz | 8009 / 8007 | 网关、服务内部调用 |
| job HTTP / job 执行器 | 5002 / 9998 | 执行器端口必须能被 Admin 访问 |
| MySQL / Redis | 3306 / 6379 | 应用访问 |
| 对象存储 | 以实际 API 地址为准 | 后端和浏览器访问；管理端口单独限制 |
| Kafka | 示例 9092 | 实际生产者、消费者访问 |
| XXL-Job Admin | 示例 9080 | 执行器访问；使用调度页面时浏览器也需可达 |

`poria-job` 的执行器源码默认也是 9999，同机部署时必须改为 9998 等未占用端口。base 和 message 当前监听端口分别为 8009、8007，但公共服务地址常量仍默认指向 8002、8001，需要显式覆盖。

目录示例，由运行账号拥有对应的写入权限：

```text
/opt/poria/
  apps/                     # 六个独立应用的 JAR
  config/
    common.yml              # 后端公共覆盖配置
    base.yml                # 对象存储配置
    job.yml                 # 执行器配置
  www/                      # 前端 dist 内部文件
  logs/                     # 应用日志和执行器日志
  data/                     # 自建中间件的数据；也可使用独立数据盘
```

应用使用普通用户运行。目录授权、系统配置修改、中间件启动及重启由部署人员执行。容器中 `127.0.0.1` 指容器自身，不能直接照抄单机主机地址。

## 3. MySQL 配置与初始化

### 服务端配置

下面是同机部署的关键参数，合并到实际 MySQL 配置中，容量参数按机器资源调整：

```ini
[mysqld]
bind-address=127.0.0.1
port=3306
character-set-server=utf8mb4
collation-server=utf8mb4_general_ci
default-time-zone='+08:00'
max_connections=200
```

多机部署改为数据库内网地址，并只允许应用服务器访问。保留正常的严格 SQL 模式，不通过关闭严格模式处理表结构或数据错误。base 表的 `utf8mb4_0900_ai_ci` 以初始化脚本为准，不会被上述服务端默认值替换。

### 初始化文件

| 文件 | 目标库 | 用途 |
|---|---|---|
| 完整 UPMS 建表与种子数据 | poria_upms | **仓库缺失**，首次部署前必须补齐 |
| [poria_base.sql](poria-platform/sql/poria_base.sql) | poria_base | 新库建库、建表 |
| [poria_message.sql](poria-platform/sql/poria_message.sql) | poria_message | 新库建库、建表，不包含业务数据 |
| [poria_upms_public_param_remarks.sql](poria-platform/sql/poria_upms_public_param_remarks.sql) | poria_upms | 已有 UPMS 表的字段补丁 |
| [pending_task_type.sql](poria-platform/poria-upms/poria-upms-biz/src/main/resources/db/pending_task_type.sql) | poria_upms | 待办任务字典 |
| [message_center_menu.sql](poria-platform/poria-upms/poria-upms-biz/src/main/resources/db/message_center_menu.sql) | poria_upms | 消息菜单和权限数据 |

先取得与当前实体、Mapper 一致的 UPMS 完整结构和经过审核的初始化数据，再执行补丁。至少需要用户、角色、菜单、关联关系、部门、字典、OAuth 客户端和 `sys_route_conf` 路由等数据。仅创建一个空 `poria_upms` 库无法完成登录和路由初始化。

base、message 脚本主要使用 `CREATE TABLE IF NOT EXISTS`，不会自动修复已有表的字段差异。旧库升级前先备份，再审核增量变更；不能把新库脚本当作完整升级脚本。当前没有自动迁移框架执行这些 SQL。

应用账号与初始化账号分开。以下为数据库维护人员准备的授权示例，替换来源 IP 和密码后使用；建表、变更由维护账号执行：

```sql
CREATE USER 'poria_app'@'<应用来源IP>' IDENTIFIED BY '<独立数据库密码>';
GRANT SELECT, INSERT, UPDATE, DELETE ON poria_upms.* TO 'poria_app'@'<应用来源IP>';
GRANT SELECT, INSERT, UPDATE, DELETE ON poria_base.* TO 'poria_app'@'<应用来源IP>';
GRANT SELECT, INSERT, UPDATE, DELETE ON poria_message.* TO 'poria_app'@'<应用来源IP>';
```

### 应用侧配置

| 环境变量 | 单机示例 | 适用服务 |
|---|---|---|
| `MYSQL_HOST` | 127.0.0.1 | upms-biz、base-biz、message-biz |
| `MYSQL_PORT` | 3306 | 同上 |
| `MYSQL_USERNAME` / `MYSQL_PASSWORD` | 实际应用账号和密码 | 同上 |
| `MESSAGE_DATABASE` | poria_message | 仅 message-biz |

UPMS、base 的库名直接写在 JDBC URL 中，`MYSQL_DATABASE` 对它们无效；改名需覆盖各服务的 `spring.datasource.url` 或 `SPRING_DATASOURCE_URL`。auth 从 UPMS 读取用户和客户端，不单独配置业务数据库。

源码 JDBC 默认 `useSSL=false`，只适合作为本文内网或同机示例。若数据库要求 TLS，应在对应服务覆盖完整 JDBC URL，并按实际证书设置校验参数。

## 4. Redis 配置

Redis 同时保存登录令牌、业务缓存、网关路由和分布式锁，不能只按可随时清空的缓存使用。各服务应连接同一个项目专用 Redis 实例及 DB 0；不同环境使用不同实例，避免相同路由键和频道互相影响。

同机配置示例：

```conf
bind 127.0.0.1
protected-mode yes
port 6379
requirepass <独立Redis密码>
databases 16
dir /opt/poria/data/redis
appendonly yes
appendfsync everysec
maxmemory 1gb
maxmemory-policy noeviction
```

`maxmemory` 按资源调整并保留进程额外内存。`noeviction` 用于避免令牌、锁或路由因内存淘汰而消失，内存不足时会拒绝写入，需要监控容量。AOF 数据应持久保存并纳入备份。

当前 [RedissonConfig.java](poria-platform/poria-common/poria-common-core/src/main/java/cn/poria/common/core/config/RedissonConfig.java) 只读取 host、port、password，并调用 `useSingleServer()`，地址前缀固定 `redis://`，没有读取 database、username 或 SSL 配置。因此本方案使用：

- 单节点 Redis，DB 0，普通 TCP 连接。
- `requirepass`，或保留默认用户并给默认用户设置密码的等效认证方式。
- 应用侧通过 `REDIS_HOST`、`REDIS_PORT`、`REDIS_PASSWORD` 配置；公共配置见下一节。

Redis Cluster、Sentinel、TLS、指定 ACL 用户以及非 0 数据库，需要同时适配 Redisson 配置后再验证。只设置 `SPRING_DATA_REDIS_DATABASE=1` 会使 Spring Redis 与 Redisson 使用不同数据库。

路由同步需要 Hash 读写和 Pub/Sub；锁需要 Lua 等命令。若使用受限 ACL，需按实际调用补齐命令与键、频道权限。

## 5. 后端公共配置与服务地址

### 运行环境变量

所有服务按实际使用的功能设置以下变量。下面是 Linux shell 的示例写法，密码和密钥填写实际值；由部署人员在运行账号环境中提供，不提交到仓库。

```bash
export SPRING_PROFILES_ACTIVE=prod
export REDIS_HOST=127.0.0.1
export REDIS_PORT=6379
export REDIS_PASSWORD='<独立Redis密码>'
export MYSQL_HOST=127.0.0.1
export MYSQL_PORT=3306
export MYSQL_USERNAME=poria_app
export MYSQL_PASSWORD='<独立数据库密码>'
export ENCODE_KEY='<UTF-8编码后恰好16字节的密钥>'
export PORIA_auth=http://127.0.0.1:3000
export PORIA_UPMS=http://127.0.0.1:4000
export PORIA_BASE=http://127.0.0.1:8009
export PORIA_MESSAGE=http://127.0.0.1:8007
```

`PORIA_auth` 的大小写按源码填写。这些变量提供服务间调用地址，**不会修改数据库中的网关路由 URI**；两处都需配置。生产环境必须覆盖源码中的数据库、Redis 地址和凭据默认值。

### common.yml

保存为 `/opt/poria/config/common.yml`，启动每个后端进程时显式加载。这里补齐了 job 配置文件没有列出的 Redis 参数，并统一 DB 0。

```yaml
spring:
  data:
    redis:
      host: ${REDIS_HOST:127.0.0.1}
      port: ${REDIS_PORT:6379}
      password: ${REDIS_PASSWORD}
      database: 0

auth:
  enable: true
  encodeKey: ${ENCODE_KEY}

springdoc:
  api-docs:
    enabled: false
  swagger-ui:
    enabled: false
```

auth、UPMS 的 `ENCODE_KEY` 与前端构建变量 `VITE_AUTH_ENCODE_KEY` 必须相同且为 16 字节。前端当前始终执行加密，不应单独关闭后端解密。

Maven 默认 profile 是 dev，可用 `-Pprod` 构建。但 UPMS 的 `spring.profiles.active` 在源码固定为 dev，因此运行环境仍应显式设置 `SPRING_PROFILES_ACTIVE=prod`。选择 prod 不会自动替换其他地址、凭据或路由。

## 6. 网关路由初始化

当前路由来自 `poria_upms.sys_route_conf`。UPMS 启动后将有效记录写入 Redis Hash `gateway_route_key`，并发布 `gateway_jvm_route_reload_topic`；网关读取同一个 Redis 加载路由。

首次启动之前，应由初始化数据准备好以下路由，避免因没有 `/auth/**` 和 `/upms/**` 而无法登录后台配置路由：

| routeId 示例 | Path | 单机 URI |
|---|---|---|
| poria-auth | /auth/** | http://127.0.0.1:3000 |
| poria-upms | /upms/** | http://127.0.0.1:4000 |
| poria-base | /base/** | http://127.0.0.1:8009 |
| poria-message | /message/** | http://127.0.0.1:8007 |

base、message 只在部署对应模块时添加。URI 使用实际 HTTP 地址，当前没有服务发现配置来解析 `lb://` 地址。

路由的 predicates 和 filters 字段是 JSON 数组。例如 auth 路由：

```json
{
  "routeId": "poria-auth",
  "routeName": "认证服务",
  "uri": "http://127.0.0.1:3000",
  "predicates": "[{\"name\":\"Path\",\"args\":{\"_genkey_0\":\"/auth/**\"}}]",
  "filters": "[]",
  "order": 0,
  "metadata": "{}"
}
```

这是当前路由模型的数据格式示例，不是可自动导入的数据库脚本。初始化时按实际表结构填写；数据库完整结构尚未补齐时，不根据模型猜测并直接执行 INSERT。

全局 `PlatRequestGlobalFilter` 已去掉第一层服务前缀，不再添加 `StripPrefix=1`。链路应为：

```text
浏览器 /api/auth/plat/login
  -> Nginx 去掉 /api：/auth/plat/login
  -> 网关匹配 /auth/**，去掉 /auth：/plat/login
  -> auth :3000
```

登录后修改路由，在后台应用路由设置，或由有 `sys_route_edit` 权限的用户调用 `PUT /api/upms/route/refresh`。正常修改不要求重启服务。

## 7. 对象存储配置

部署 base-biz 时必须提供 endpoint、region、access key、secret key。当前 YAML 的这些默认值为空，OSS 客户端默认启用；直接关闭 `oss.enable` 可能导致依赖该客户端的上传组件无法启动。

### S3 兼容存储

如采用本地自建 MinIO 或其他 S3 兼容服务，按以下方式设置 `/opt/poria/config/base.yml`，并按选定服务版本验证：

```yaml
oss:
  endpoint: https://files.example.com
  region: us-east-1
  access-key: ${OSS_ACCESS_KEY}
  secret-key: ${OSS_SECRET_KEY}
  path-style-access: true
bucket:
  publicBucket: poria-public
  privateBucket: poria-private
```

`us-east-1` 只是区域示例，必须与存储端配置一致。endpoint 填 S3 API 地址，不填管理控制台地址；它也会用于生成访问链接，所以后端与浏览器都必须能访问。使用反向代理时保持 Host、路径及签名查询参数，不在签名后任意替换域名或添加路径前缀。

对应环境变量为 `OSS_ENDPOINT`、`OSS_REGION`、`OSS_ACCESS_KEY`、`OSS_SECRET_KEY`、`OSS_PATH_STYLE_ACCESS`、`PUBLIC_BUCKET`、`PRIVATE_BUCKET`；可通过现有 application.yml 配置，不一定另建 base.yml。现有 YAML 中 `OSS_PATH_STYLE_ACCESS` 默认 false，自建路径式存储要显式改为 true。

存储侧需要完成：

1. 持久化对象数据，准备 `poria-public` 和 `poria-private` 两个桶。
2. 公共桶仅开放所需对象的匿名读取；写入、删除仍需认证。私有桶不开放匿名读取。
3. 应用账号获得所需的桶检查、对象读写删除权限。代码会检查桶并尝试创建；若不允许自动建桶，提前创建并保留必要检查权限。
4. 浏览器直传时配置 CORS，允许实际前端来源、所需 PUT/POST/GET/HEAD 方法及请求头，按需暴露 ETag。通过后端上传的请求不等同于浏览器直传。
5. 上传验收覆盖公共访问、私有访问受限、临时链接和删除；数据与元数据一并备份。

普通上传、私有文件访问和预签名 PUT 使用 S3 客户端，但 `/base/api/file/signature` 仍使用阿里云 OSS 表单签名实现。该接口不能仅通过修改 endpoint 认定兼容 MinIO；如前端依赖此接口，需选择阿里云 OSS 或先修改实现并验证。

### 阿里云 OSS

使用实际 OSS endpoint、对应 region 和桶名，`path-style-access` 设为 false，按桶域名访问规则设置 DNS、证书和 CORS。若使用云对象存储，文件将存储到该服务；实际传输须按用户授权的数据范围操作。

## 8. Nginx 与前端部署

在 `vue/.env.production.local` 或构建环境提供：

```dotenv
VITE_API_PREFIX=/api
VITE_AUTH_CLIENT_ID=<UPMS中的客户端ID>
VITE_AUTH_CLIENT_SECRET=<与UPMS一致的客户端凭据>
VITE_AUTH_ENCODE_KEY=<与auth和UPMS一致的16字节密钥>
VITE_AUTH_USER_TYPE=ADMIN_PWD
VITE_AUTH_SCOPE=server
VITE_XXL_JOB_ADMIN_URL=
```

`VITE_*` 会进入浏览器构建产物，不用于保存数据库或存储密钥。OAuth 客户端需包含 `plat,refresh_token` 授权类型、`server` scope，以及 `additional_information` 中的 `{"allowedLoginTypes":["ADMIN_PWD"]}`；账号、角色、权限需完整初始化。管理员用户密码按当前 BCrypt 方式准备，不直接填明文。

生产配置中即使 `VITE_API_PREFIX` 为空，当前 `http.js` 也会回退 `/api`。生产不使用 Vite 开发代理，必须由 Nginx 提供对应转发。

以下 server 块放在实际 Nginx 的 http 上下文中，替换域名和证书路径。示例要求证书和目录已经准备好：

```nginx
server {
    listen 80;
    server_name platform.example.com;
    return 301 https://$host$request_uri;
}

server {
    listen 443 ssl;
    server_name platform.example.com;
    ssl_certificate /opt/poria/config/tls/fullchain.pem;
    ssl_certificate_key /opt/poria/config/tls/privkey.pem;

    root /opt/poria/www;
    index index.html;
    client_max_body_size 100m;

    location /api/ {
        proxy_pass http://127.0.0.1:9999/;
        proxy_http_version 1.1;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
        proxy_connect_timeout 5s;
        proxy_read_timeout 60s;
    }

    location = /index.html {
        add_header Cache-Control "no-cache" always;
    }

    location / {
        try_files $uri $uri/ /index.html;
    }
}
```

`proxy_pass` 末尾的 `/` 用于去掉 `/api/`。例如 `/api/base/api/file/upload/public` 转发到网关为 `/base/api/file/upload/public`，网关继续去掉 `/base`。

Nginx 的 100MB 是入口请求上限，UPMS 当前单文件 20MB、请求 100MB，base 默认文件和请求均为 50MB，需分别按业务统一。前端 Axios 超时当前为 15 秒；增加 Nginx 超时不会自动增加前端等待时间。

前端生产页面使用 HTTPS，保证 Web Crypto 的安全上下文。多域名部署时同步调整网关 CORS；同域部署使用上述 `/api` 方案即可。

## 9. Kafka：按功能启用

未使用 IM 回调和业务 Kafka 投递时，不启用 `kafka`、`log` 附加 profile。当前没有发现实际 `@KafkaListener` 消费者，仅启动 Kafka 不会形成完整消费或延时处理链路。

### Broker 侧

- `advertised.listeners` 返回所有应用都能访问的地址；不能将容器名或 localhost 公布给无法访问该地址的客户端。
- listeners、安全协议和凭据与应用一致。下面示例按受控内网 `PLAINTEXT`，需要认证时改用与服务端一致的 SASL 配置。
- 持久化数据目录，按实际调用预建主题及权限。当前 IM 回调主题见 [TXMsgCallBackService.java](poria-platform/poria-message/poria-message-biz/src/main/java/cn/poria/message/service/im/tx/service/TXMsgCallBackService.java)；延时生产使用 `PORIA_DELAY_QUEUE`，日志使用 `poria-log`。
- 单 Broker 的主题副本数只能设为 1；生产多节点按实际节点数配置副本与可用性，不能复制单节点容错预期。

仓库未包含 Broker 安装包、镜像或 KRaft/ZooKeeper 集群配置，应按选定 Kafka 发行版补齐服务端安装步骤。

### message-biz 侧

```bash
export SPRING_PROFILES_INCLUDE=kafka
export KAFKA_BOOTSTRAP_SERVERS='<应用可达的Broker地址>:9092'
export KAFKA_SECURITY_PROTOCOL=PLAINTEXT
export MESSAGE_KAFKA_ENABLED=false
```

`MESSAGE_KAFKA_ENABLED` 只控制监听器自动启动，不负责创建自定义生产者。`poriaKafkaTemplate` 由 `kafka` profile 创建，必须同时启用该 profile。

如 Broker 使用 SCRAM 认证，增加或覆盖：

```bash
export KAFKA_SECURITY_PROTOCOL=SASL_PLAINTEXT
export KAFKA_SASL_MECHANISM=SCRAM-SHA-512
export KAFKA_SASL_JAAS_CONFIG='org.apache.kafka.common.security.scram.ScramLoginModule required username="<账号>" password="<密码>";'
```

`SASL_PLAINTEXT` 提供认证，不加密连接。若服务端要求 TLS，需进一步核对自定义生产者的 SSL 参数传递；当前 `KafkaAutoConfiguration` 仅转交地址、序列化、安全协议、SASL mechanism 和 JAAS，不能假定其他 YAML 参数均会生效。

公共库的 kafka 配置与 message-biz 的默认值不同，其他应用启用时应明确覆盖认证参数。Logback 使用独立的 `KAFKA_HOST`，不会自动继承业务生产者的 SASL 设置；启用 `log` 前还需核对其配置和公共管理端口 7888，避免同机冲突。

## 10. XXL-Job：按功能启用

Admin 是仓库外的独立应用，按 2.3.1 配套准备安装包、初始化 SQL 和数据库连接，并修改管理员凭据和通信 Token。Admin 数据库与业务库分开，不使用 poria-job 自动建库。

保存为 `/opt/poria/config/job.yml`：

```yaml
xxl:
  job:
    accessToken: ${XXL_JOB_ACCESS_TOKEN}
    admin:
      addresses: http://127.0.0.1:9080/xxl-job-admin
    executor:
      appname: poria-job
      address: http://127.0.0.1:9998/
      ip: 127.0.0.1
      port: 9998
      logpath: /opt/poria/logs/xxl-job
      logretentiondays: 30
```

上面的回环地址仅用于 Admin、执行器同机且不跨容器的情况。多机或容器场景填写双向可达的地址：执行器可访问 Admin，Admin 可访问执行器的 9998 端口。Admin 的执行器分组 AppName 填 `poria-job`，双方 Token 一致。

若按容器部署 Admin，可使用主机 9080 映射其 HTTP 端口，不能把默认映射当作所有安装方式的固定值。前端定时任务页面还需设置浏览器可达的 HTTPS `VITE_XXL_JOB_ADMIN_URL`，包含 `/xxl-job-admin/`，并满足 iframe 和登录 Cookie 要求。

当前没有实际 `@XxlJob` 任务方法，部署执行器不等于已有可运行的业务任务。需先实现处理器，再在 Admin 配置相同 JobHandler、Cron、参数及失败策略。

## 11. 构建与人工启动顺序

### 构建

以下命令由部署人员执行。本次整理文档未运行构建，也未下载依赖；联网获取依赖时按环境的数据和网络授权要求操作。

在 `poria-platform` 目录构建现有六个应用及它们的依赖，可避免为部署目的构建尚未接入的 Seata 模块：

```bash
mvn -Pprod -pl poria-auth,poria-gateway,poria-upms/poria-upms-biz,poria-base/poria-base-biz,poria-message/poria-message-biz,poria-job -am -DskipTests package
```

仅部署基础管理时将 `-pl` 缩减为 `poria-auth,poria-gateway,poria-upms/poria-upms-biz`。产物位于各应用的 target 目录，按父 POM 的 finalName 规则分别为 `poria-auth.jar`、`poria-gateway.jar`、`poria-upms-biz.jar`、`poria-base-biz.jar`、`poria-message-biz.jar`、`poria-job.jar`。

在 `vue` 目录、已准备好前端生产环境变量后：

```bash
npm ci
npm run build
```

把 `dist` 内的 index.html 和 assets 等文件部署到 `/opt/poria/www`，不要在 www 下再嵌套一层 dist。生产环境变量在构建时固化，修改后需要重新构建前端。

### 启动示例

由部署人员先加载第 5 节环境变量，再在普通用户进程中执行。保留 JAR 自带配置，通过 additional-location 叠加外部文件：

```bash
java -Duser.timezone=Asia/Shanghai -jar /opt/poria/apps/poria-upms-biz.jar --spring.config.additional-location=file:/opt/poria/config/common.yml
```

auth、gateway、message 使用同样方式替换 JAR 文件；base 同时加载对象存储配置：

```bash
java -Duser.timezone=Asia/Shanghai -jar /opt/poria/apps/poria-base-biz.jar --spring.config.additional-location=file:/opt/poria/config/common.yml,file:/opt/poria/config/base.yml
```

job 同时加载 common.yml、job.yml，并提供 `XXL_JOB_ACCESS_TOKEN`。每个应用各自运行一个进程，按实际容量另行设置 JVM 内存。外部文件必须存在；仅将文件放在任意目录不会自动被读取。

人工操作顺序：

1. 准备 MySQL、Redis，导入完整 UPMS 初始化数据和需要的模块 SQL。
2. 确认 OAuth 客户端、管理员权限和初始路由，核对所有实际地址。
3. 使用 base 时准备对象存储；使用 Kafka 或任务时准备对应组件。
4. 启动 upms-biz，检查路由同步完成；再启动 auth、gateway 及需要的业务服务。
5. 启动需要的 Admin、job，完成双向连通和执行器注册检查。
6. 部署前端，检查 Nginx 配置，再由部署人员应用配置、开放入口并验收。

## 12. 验收与排查

| 检查项 | 预期与排查方向 |
|---|---|
| MySQL 初始化 | 三个业务库按部署范围存在；UPMS 表和种子数据完整；应用账号可按授权读写 |
| Redis | 从各应用环境使用相同地址和 DB 0；能够认证、读写及订阅，数据持久保存 |
| 路由同步 | UPMS 日志出现初始化完成；Redis `gateway_route_key` 有所需路由；URI 使用实际端口 |
| 健康检查 | 从服务器内部访问实际端口的 `/actuator/health`，根据启用组件检查状态；job 还有执行器端口，不能仅看 5002 |
| 登录与续期 | HTTPS 页面登录成功，刷新令牌、退出可用；失败时检查客户端授权类型、allowedLoginTypes、密钥和 Redis |
| API 返回 404 | 检查初始路由、Path、Redis 一致性，以及 Nginx 与网关是否各移除了一层正确前缀 |
| API 返回 502/503 | 检查服务实际监听端口、`PORIA_*` 和路由 URI；重点核对 base 8009、message 8007 |
| 前端深层地址刷新 | 如 `/message/announcement/index` 可直接刷新，Nginx 回退 index.html；API 请求不回退页面 |
| 文件功能 | 公共文件可读、私有文件不能匿名读、预签名地址可达，浏览器直传满足 CORS |
| 消息功能 | 模板、菜单权限、字典和接收人查询正常；涉及外部短信或 IM 时按已授权范围单独联调 |
| Kafka | 实际 Broker 地址可达、认证一致、主题存在；验证真实投递结果及消费实现 |
| XXL-Job | Admin 能看到正确 AppName 和可达的执行器地址；实际任务上线前完成处理器验证 |

服务配置修改后是否需要重启由部署人员判断并执行。路由管理已提供刷新机制；前端环境变量变更需要重新构建部署。

首次从空环境部署的主要缺口是完整 UPMS 初始化结构和种子数据，其次是环境地址、对象存储参数及按需功能的外部组件。补齐这些内容后，再按上述顺序做运行验收。
