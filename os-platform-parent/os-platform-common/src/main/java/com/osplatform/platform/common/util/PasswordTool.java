package com.osplatform.platform.common.util;

import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

/**
 * 初始管理员密码哈希生成工具。
 *
 * <p>用法：{@code mvn -q -f os-platform-parent/pom.xml -pl os-platform-server exec:java -Dexec.args="明文密码"}，
 * 取日志末尾输出的 BCrypt 哈希写入 docs/db/002_init_admin.sql。</p>
 *
 * @author os-platform
 */
@Slf4j
public final class PasswordTool {

    private PasswordTool() {
    }

    public static void main(String[] args) {
        if (args.length != 1 || args[0].trim().isEmpty()) {
            log.error("用法: mvn -q -f os-platform-parent/pom.xml -pl os-platform-server exec:java -Dexec.args=\"明文密码\"");
            return;
        }
        String hash = new BCryptPasswordEncoder().encode(args[0]);
        log.info("BCrypt 哈希: {}", hash);
    }
}
