package com.example.blockchain;

import com.example.blockchain.config.BlockchainProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

/**
 * 应用入口。
 */
@SpringBootApplication
@EnableConfigurationProperties(BlockchainProperties.class)
public class BlockchainCoinApplication {

    public static void main(String[] args) {
        SpringApplication.run(BlockchainCoinApplication.class, args);
    }
}
