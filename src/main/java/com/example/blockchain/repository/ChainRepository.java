package com.example.blockchain.repository;

import com.example.blockchain.model.ChainState;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;

/**
 * 单文件 JSON 快照持久化。写入采用「临时文件 + 原子替换」，避免写一半导致链与账户不一致。
 */
public class ChainRepository {

    private final ObjectMapper objectMapper;
    private final Path snapshotPath;

    public ChainRepository(String path) {
        this.snapshotPath = Paths.get(path).toAbsolutePath();
        this.objectMapper = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);
    }

    /**
     * 保存快照：先写临时文件，落盘成功后原子替换正式快照文件。
     */
    public synchronized void save(ChainState state) {
        try {
            Files.createDirectories(snapshotPath.getParent());
            Path tmp = snapshotPath.resolveSibling(snapshotPath.getFileName() + ".tmp");
            objectMapper.writeValue(tmp.toFile(), state);
            try {
                Files.move(tmp, snapshotPath, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, snapshotPath, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            throw new IllegalStateException("快照持久化失败：" + e.getMessage(), e);
        }
    }

    /**
     * 加载快照；文件不存在返回 null。
     */
    public synchronized ChainState load() {
        if (!Files.exists(snapshotPath)) {
            return null;
        }
        try {
            return objectMapper.readValue(snapshotPath.toFile(), ChainState.class);
        } catch (IOException e) {
            throw new IllegalStateException("快照读取失败：" + e.getMessage(), e);
        }
    }

    public Path getSnapshotPath() {
        return snapshotPath;
    }
}
