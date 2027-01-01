package com.example.blockchain.common;

/**
 * 全局常量。集中定义地址前缀、哈希长度、分隔符、签名算法等，避免各处硬编码。
 */
public final class Constants {

    private Constants() {
    }

    /** 账户地址前缀 */
    public static final String ADDRESS_PREFIX = "0x";

    /** SHA-256 摘要的十六进制字符个数 */
    public static final int HASH_HEX_LENGTH = 64;

    /** 创世块 previousHash 与空 Merkle 根的约定值：64 个 0 */
    public static final String ZERO_HASH = "0".repeat(HASH_HEX_LENGTH);

    /** 规范化串字段分隔符 */
    public static final String FIELD_SEPARATOR = "|";

    /** 数字签名算法（确定性签名，保证 txId 可复现） */
    public static final String SIGNATURE_ALGORITHM = "SHA256withRSA";

    /** RSA 密钥长度（位） */
    public static final int RSA_KEY_SIZE = 2048;
}
