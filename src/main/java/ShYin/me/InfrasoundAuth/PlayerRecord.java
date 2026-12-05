package ShYin.me.InfrasoundAuth;

public class PlayerRecord {
    public String gameName;
    public String passwordHash;
    public String passwordSalt;
    public String registeredAt;
    public String lastLoginAt;
    public String lastVerifiedAt;
    public String lastIp;
    public String generatedUuid;
    public long lockedUntil;
    public boolean rememberLogin;
    public String rememberIp = "";
    public long rememberUntil;
    public String lastWorld;
    public double lastX, lastY, lastZ;
    public float lastYaw, lastPitch;
}