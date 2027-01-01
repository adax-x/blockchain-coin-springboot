package com.example.blockchain.crypto;

import com.example.blockchain.common.Constants;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class MerkleUtilsTest {

    @Test
    void emptyListReturnsZeroHash() {
        assertEquals(Constants.ZERO_HASH, MerkleUtils.computeMerkleRoot(List.of()));
        assertEquals(Constants.ZERO_HASH, MerkleUtils.computeMerkleRoot(null));
    }

    @Test
    void singleLeafRootEqualsLeaf() {
        String leaf = "a".repeat(64);
        assertEquals(leaf, MerkleUtils.computeMerkleRoot(List.of(leaf)));
    }

    @Test
    void twoLeaves() {
        String a = "a".repeat(64);
        String b = "b".repeat(64);
        assertEquals(CryptoUtils.sha256Hex(a + b), MerkleUtils.computeMerkleRoot(List.of(a, b)));
    }

    @Test
    void oddLeavesDuplicateLast() {
        String a = "a".repeat(64);
        String b = "b".repeat(64);
        String c = "c".repeat(64);
        // 3 个叶子 -> 复制 c -> (a,b) 与 (c,c) 两两哈希
        String left = CryptoUtils.sha256Hex(a + b);
        String right = CryptoUtils.sha256Hex(c + c);
        String expected = CryptoUtils.sha256Hex(left + right);
        assertEquals(expected, MerkleUtils.computeMerkleRoot(List.of(a, b, c)));
    }

    @Test
    void tamperingChangesRoot() {
        String a = "a".repeat(64);
        String b = "b".repeat(64);
        String root1 = MerkleUtils.computeMerkleRoot(List.of(a, b));
        String root2 = MerkleUtils.computeMerkleRoot(List.of(a, "c".repeat(64)));
        assertNotEquals(root1, root2);
    }
}
