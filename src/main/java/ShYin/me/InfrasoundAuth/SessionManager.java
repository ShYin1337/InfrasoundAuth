package ShYin.me.InfrasoundAuth;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 管理玩家登录会话、验证状态、转服状态以及 backend 预验证标记。
 *
 * <p>线程约束：{@code sessions} 与 {@code authenticated} 仅在主线程读写；
 * {@code transferring} 与 {@code backendPreVerified} 使用并发集合，
 * 因为可能被异步 pre-login 事件或调度任务访问。</p>
 */
public class SessionManager {

    public enum Mode {
        REGISTER_PASSWORD,
        LOGIN_PASSWORD,
        CHANGE_PASSWORD
    }

    public static final class Session {
        public final Mode mode;
        public String oldPassword;
        public int failedAttempts;
        public long lockedUntil;

        public Session(Mode mode) {
            this.mode = mode;
        }
    }

    /** 交互式会话（聊天输入流程）。仅主线程访问。 */
    private final Map<UUID, Session> sessions = new HashMap<>();

    /** 已完成登录验证的玩家。 */
    private final Set<UUID> authenticated = ConcurrentHashMap.newKeySet();

    /** 正在执行转服倒计时/传送的玩家。 */
    private final Set<UUID> transferring = ConcurrentHashMap.newKeySet();

    /** pre-login 阶段已验证、等待 backend 主线程消费的玩家。 */
    private final Set<UUID> backendPreVerified = ConcurrentHashMap.newKeySet();

    // ---------- 会话 ----------

    public Session get(UUID uuid) {
        return sessions.get(uuid);
    }

    public Session getOrCreate(UUID uuid, Mode mode) {
        return sessions.computeIfAbsent(uuid, k -> new Session(mode));
    }

    public void remove(UUID uuid) {
        sessions.remove(uuid);
    }

    // ---------- 验证状态 ----------

    public boolean isVerified(UUID uuid) {
        return authenticated.contains(uuid);
    }

    public void markVerified(UUID uuid) {
        authenticated.add(uuid);
    }

    public void clearVerified(UUID uuid) {
        authenticated.remove(uuid);
    }

    // ---------- 转服状态 ----------

    public boolean isTransferring(UUID uuid) {
        return transferring.contains(uuid);
    }

    public void markTransferring(UUID uuid) {
        transferring.add(uuid);
    }

    public void clearTransferring(UUID uuid) {
        transferring.remove(uuid);
    }

    // ---------- Backend 预验证 ----------

    public boolean consumeBackendPreVerified(UUID uuid) {
        return backendPreVerified.remove(uuid);
    }

    public void markBackendPreVerified(UUID uuid) {
        backendPreVerified.add(uuid);
    }

    // ---------- 生命周期 ----------

    /** 玩家退出时清空其全部状态。 */
    public void cleanup(UUID uuid) {
        sessions.remove(uuid);
        authenticated.remove(uuid);
        transferring.remove(uuid);
    }

    // ---------- 锁定 ----------

    /** 会话锁定与账号锁定取较晚者。 */
    public long lockedUntil(UUID uuid, PlayerRecord record) {
        long t = 0L;
        Session s = sessions.get(uuid);
        if (s != null) t = Math.max(t, s.lockedUntil);
        if (record != null) t = Math.max(t, record.lockedUntil);
        return t;
    }

    public boolean isLocked(UUID uuid, PlayerRecord record) {
        return lockedUntil(uuid, record) > System.currentTimeMillis();
    }

    /** 剩余锁定秒数，向上取整。 */
    public long remainingLockSeconds(UUID uuid, PlayerRecord record) {
        return Math.max(0L, (lockedUntil(uuid, record) - System.currentTimeMillis() + 999L) / 1000L);
    }
}