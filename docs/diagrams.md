# 系统配图（Mermaid 源码）

> 本文共 7 幅矢量配图，覆盖系统架构、交易状态机、出块与校验流程、结算与启动恢复流程。
> GitHub / Typora / VS Code 可直接渲染 Mermaid；也可在 draw.io（Edit → Insert → Advanced → Mermaid）或 mermaid.live 中导出 SVG。

## 1. 系统总体架构图

```mermaid
flowchart TB
    subgraph 接口层["接口层 Controller（/api/v1）"]
        AC["Account<br/>Controller<br/>账户注册/查询"]
        TC["Transaction<br/>Controller<br/>转账/交易查询"]
        BC["Block<br/>Controller<br/>出块/区块查询"]
        CC["Chain<br/>Controller<br/>链校验/篡改演示"]
    end

    subgraph 业务层["业务层 Service"]
        LS["LedgerService<br/>全局锁 · 校验 · 结算<br/>出块 · 链校验 · 创世初始化"]
    end

    subgraph 基础设施["基础设施层"]
        CR["ChainRepository<br/>JSON 原子快照"]
        CU["CryptoUtils / MerkleUtils<br/>RSA-2048 · SHA-256 · Merkle"]
        MD["领域模型<br/>Account / Transaction<br/>Block / ChainState"]
        CFG["BlockchainProperties<br/>chainId · difficulty<br/>storage · genesis"]
    end

    FS[("blockchain-snapshot.json<br/>链 + 账户 + 交易 + 待打包池")]
    KEY[("genesis.key<br/>创世私钥（不入库）")]

    AC --> LS
    TC --> LS
    BC --> LS
    CC --> LS
    LS --> CR
    LS --> CU
    LS --> MD
    LS --> CFG
    CR --> FS
    LS -.仅首次生成/读取.-> KEY
```

## 2. 交易状态机图

```mermaid
stateDiagram-v2
    [*] --> PENDING : 提交校验通过\n扣减/增加余额 · 发送方 nonce+1 · 加入待打包池 · 写快照
    PENDING --> CONFIRMED : POST /blocks/mine\n按入池顺序打包 · PoW 出块 · 记录高度与确认时间
    PENDING --> FAILED : 入池后快照写入失败\n回滚余额与 nonce · 移出待打包池（仅留痕）
    CONFIRMED --> [*]
    FAILED --> [*]
```

## 3. PoW 出块流程图

```mermaid
flowchart TD
    A["POST /api/v1/blocks/mine<br/>获取全局锁"] --> B{"待打包池非空？"}
    B -- 否 --> R["拒绝：交易池为空，无法出块"]
    B -- 是 --> C["按入池顺序取交易，计算 Merkle 根（叶子 = txId）<br/>设置 height、previousHash、timestamp、difficulty<br/>blockNonce = 0"]
    C --> D["hash = SHA-256(区块头规范化串)<br/>hash 不以 difficulty 个 0 开头则 blockNonce++ 继续搜索"]
    D --> E["追加区块；交易置 CONFIRMED<br/>写 blockHeight 与 confirmedAt；清空池"]
    E --> F["repository.save(state)（临时文件 + 原子替换）<br/>释放锁，返回区块"]
```

## 4. 链完整性校验流程图

```mermaid
flowchart TD
    A["GET /api/v1/chain/validate<br/>获取全局锁"] --> B{"区块列表为空？"}
    B -- 是 --> R["失败：链为空"]
    B -- 否 --> C["遍历区块 i = 0 .. n-1：重算 txId、Merkle 根、区块哈希并比对<br/>i = 0 校验 previousHash = 0^64<br/>i ≥ 1 校验 previousHash 衔接与前导零满足"]
    C -.还有后续区块.-> C
    C --> E{"details 为空？"}
    E -- 是 --> L["返回 valid=true（校验通过）"]
    E -- 否 --> M["返回 valid=false + 异常列表"]
```

## 5. 交易校验与拒绝流程图

```mermaid
flowchart TD
    A["POST /api/v1/transactions<br/>Bean Validation → 获取全局锁"] --> B{"金额·地址·账户存在？"}
    B -- 否：金额 / 地址 / 账户不存在 --> R["拒绝：不改动任何状态，不写入交易记录"]
    B -- 是 --> C["重组规范化串，计算 txId"]
    C --> D{"验签通过？"}
    D -- 否：签名无效 --> R
    D -- 是 --> E{"nonce 一致？"}
    E -- 否：nonce 错误（防重放） --> R
    E -- 是 --> F{"余额充足？"}
    F -- 否：余额不足 --> R
    F -- 是 --> G["校验通过，进入结算（见图 5-2）"]
```

## 6. 结算、入池与持久化回滚流程图

```mermaid
flowchart TD
    A["校验通过（仍持有全局锁）"] --> B["结算：发送方余额 − amount<br/>接收方余额 + amount；发送方 nonce + 1"]
    B --> C["构造交易：status = PENDING<br/>blockHeight / confirmedAt = null<br/>写入 transactions 表，加入 pendingPool 尾部"]
    C --> D["repository.save(state)<br/>临时文件 + 原子替换"]
    D -- 成功 --> E["释放锁，返回交易（PENDING）"]
    D -- 异常 --> F["回滚：余额还原、nonce − 1、移出待打包池<br/>交易置 FAILED，返回业务码 500"]
```

## 7. 启动初始化与恢复流程图

```mermaid
flowchart TD
    A["应用启动：@PostConstruct init()"] --> B["repository.load() 读取 JSON 快照"]
    B --> C{"快照存在且可解析？"}
    C -- 解析异常 --> X["抛出 IllegalStateException<br/>快照读取失败，Spring 启动失败"]
    C -- 不存在 --> G["首次初始化：解析或生成创世私钥<br/>（环境变量 → data/genesis.key → 自动生成）<br/>校验派生地址；创建创世账户与创世块<br/>写入初始快照"]
    C -- 存在 --> D["validateChainInternal(loaded)<br/>校验哈希、衔接、Merkle 根、txId、PoW"]
    D --> E{"valid？"}
    E -- 否 --> Y["抛出 IllegalStateException<br/>链完整性校验失败，拒绝启动"]
    E -- 是 --> F["state = loaded<br/>恢复区块、账户、交易记录、待打包池<br/>对外提供服务"]
    G --> F
```
