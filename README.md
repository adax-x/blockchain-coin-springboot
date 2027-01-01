# 基于 Spring Boot 的简化数字货币交易系统

> 一个可运行的单节点简化数字货币交易系统后端，围绕账户模型、数字签名与链式账本展开。

本项目实现了一个可运行的单节点简化数字货币交易系统后端，覆盖区块链核心概念：账户模型、非对称签名验签、Merkle 树、工作量证明（PoW）、链式账本与防篡改检测。

## 技术栈

- Java 17（LTS）、Spring Boot 3.5.x
- Maven 3.9+、JUnit 5
- 密码学：JDK `java.security` / `javax.crypto`，`SHA256withRSA`（RSA 2048）+ SHA-256
- 持久化：单文件 JSON 全量快照（临时文件 + 原子替换）
- 部署：Docker（数据卷挂载持久化目录）

## 功能特性

我实现的功能包括：

- 注册账户并生成 RSA 密钥对，由公钥派生地址（`0x` + SHA-256(公钥)）
- 创世账户与固定初始供应量（无挖矿发行、无区块奖励）
- 转账交易：规范化串签名、验签、nonce 防重放、余额结算
- 简化确认模型：交易提交校验通过后立即结算入池，出块只打包上链
- PoW 出块（十六进制前导零难度）、Merkle 根、链完整性校验
- 篡改演示接口（仅 demo/test profile，改内存副本，不影响全局状态）
- 单文件原子快照、启动恢复、全局锁并发控制
- 统一返回结构 `Result<T>` + 全局异常处理

## 目录结构

```
blockchain-coin/
├── src/main/java/com/example/blockchain/
│   ├── BlockchainCoinApplication.java
│   ├── controller/     # REST 接口
│   ├── service/        # 账本核心（账户、交易、出块、链校验）
│   ├── model/          # Block / Transaction / Account / ChainState
│   ├── repository/     # 快照持久化读写与恢复
│   ├── crypto/         # 密钥、签名、哈希、Merkle
│   ├── dto/            # 请求/响应 DTO
│   ├── config/         # 配置绑定
│   ├── exception/      # 异常与全局处理
│   └── common/         # Result、常量
├── src/main/resources/application.yml
├── src/test/java/...   # 单元测试、集成测试、篡改矩阵与故障注入测试
├── Dockerfile
├── docker-compose.yml
└── docs/
    └── diagrams.md        # 配图（Mermaid 源码）
```

仓库包含代码、配置、测试与配图源码。

## 本地启动

前置：JDK 17+、Maven 3.9+。

```bash
mvn spring-boot:run
```

或打包运行：

```bash
mvn clean package -DskipTests
java -jar target/blockchain-coin-1.0.0.jar
```

首次启动会自动创建创世账户（私钥写入 `data/genesis.key`，控制台提示备份）与创世块，随后服务监听 `http://localhost:8080`。

> 创世私钥也可通过环境变量 `GENESIS_PRIVATE_KEY`（Base64，PKCS#8）提供，优先于自动生成。

## Docker 启动

```bash
docker compose up --build
```

持久化目录挂载到本机 `./data`。我在 Docker Desktop 29.6.2 上实测通过了镜像构建、容器运行、数据卷持久化、容器重启恢复、docker compose 编排以及容器内 demo 演示。

> 构建阶段需要从 Docker Hub 拉取基础镜像并从 Maven Central 下载依赖。如果直连超时，请先为 Docker 配置可用的镜像源，或拉取 `maven:3.9-eclipse-temurin-17` 与 `eclipse-temurin:17-jre` 后重新打上同名标签再执行上述命令；也可在 `docker-compose.yml` 中通过 `GENESIS_PRIVATE_KEY` 环境变量注入创世私钥。

## 接口清单（前缀 `/api/v1`）

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/accounts` | 注册账户，返回地址、公钥、私钥（仅此一次）、初始余额 |
| GET | `/accounts/{address}` | 查询账户信息与余额（不返回私钥） |
| GET | `/accounts` | 查询全部账户 |
| POST | `/transactions` | 发起签名转账交易（提交规范化字段 + 签名） |
| GET | `/transactions/{txId}` | 按 ID 查询交易（含状态、区块高度、确认时间） |
| GET | `/transactions?address=&status=` | 查询某地址历史交易，可按状态过滤 |
| GET | `/transactions/pending` | 查询待打包交易池（仅 PENDING） |
| POST | `/blocks/mine` | 从交易池打包并 PoW 出块（空池拒绝） |
| GET | `/blocks` | 查询区块列表（高度、哈希、时间戳、交易数） |
| GET | `/blocks/{height}` | 查询指定高度区块详情 |
| GET | `/chain/validate` | 校验全链完整性，返回结果与出错位置 |
| POST | `/chain/tamper-demo` | 篡改演示（仅 demo/test profile） |

## 交易提交流程

客户端签名时，被签名串为固定顺序拼接：

```
from|to|amount|nonce|timestamp|chainId
```

交易 ID 为 `SHA-256(上述规范化串 + "|" + signature)`（含签名）。提交 `POST /transactions` 时携带以上字段与 Base64 签名，服务端验签通过后结算余额、nonce 自增并入待打包池。

## 测试

```bash
mvn test
```

我共编写了 38 个 JUnit 5 测试用例，覆盖：密钥生成与签名验签、地址派生、txId 计算、Merkle（含奇数复制）、交易余额与 nonce 校验、nonce 防重放、PoW 出块、链完整性校验、篡改检测、重启恢复，以及 17 组链篡改矩阵用例和 2 项持久化故障注入用例（提交失败回滚、出块持久化失败后重启恢复）。

此外，我还完成了 44 项接口级端到端检查（原生进程与 Docker 容器各一轮）、15 类磁盘快照篡改启动拒绝实验、20 项持久化故障注入检查与 PoW 难度—耗时基准测试，详细结果见测试代码与实验记录。

## 演示流程

### 一键演示（推荐）

以 `demo` profile 启动，自动跑通「注册 → 创世转账 → 签名结算 → PoW 出块 → 链校验 → 防篡改检测」，并打印分步演示稿：

```bash
mvn spring-boot:run -Dspring-boot.run.profiles=demo
```

或打包运行：

```bash
mvn clean package -DskipTests
java -jar target/blockchain-coin-1.0.0.jar --spring.profiles.active=demo
```

> 演示使用独立账本 `data/demo/`，不会影响正式数据；重复运行前删除 `data/demo/` 即可。如果中文乱码，请使用 UTF-8 终端（Windows Terminal / VS Code）或先执行 `chcp 65001`。

### 手动接口调用顺序

1. `POST /accounts` 注册一个接收账户，记录其地址与（本次返回的）私钥。
2. 用创世私钥（`data/genesis.key`）对一笔转账签名，`POST /transactions` 提交，返回状态 `PENDING`，创世余额已扣减。
3. `POST /blocks/mine` 出块，交易变为 `CONFIRMED` 并记录区块高度。
4. `GET /chain/validate` 校验通过。
5. 以 `demo` profile 启动后 `POST /chain/tamper-demo`，返回校验失败结果，原链不受影响。
