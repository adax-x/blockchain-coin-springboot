package com.example.blockchain.crypto;

import com.example.blockchain.common.Constants;

import java.util.ArrayList;
import java.util.List;

/**
 * Merkle 树工具。
 * <ul>
 *   <li>叶子节点使用完整交易哈希（txId，含签名）；</li>
 *   <li>空交易列表的 Merkle 根固定为 64 个 0；</li>
 *   <li>奇数节点时复制最后一个节点补齐为偶数（不做提升处理）；</li>
 *   <li>逐层两两拼接哈希：parent = SHA-256(leftHex + rightHex)。</li>
 * </ul>
 */
public final class MerkleUtils {

    private MerkleUtils() {
    }

    public static String computeMerkleRoot(List<String> txIds) {
        if (txIds == null || txIds.isEmpty()) {
            return Constants.ZERO_HASH;
        }
        List<String> level = new ArrayList<>(txIds);
        while (level.size() > 1) {
            if (level.size() % 2 != 0) {
                level.add(level.get(level.size() - 1));
            }
            List<String> next = new ArrayList<>(level.size() / 2);
            for (int i = 0; i < level.size(); i += 2) {
                next.add(CryptoUtils.sha256Hex(level.get(i) + level.get(i + 1)));
            }
            level = next;
        }
        return level.get(0);
    }
}
