package top.mcocet.orcak.database;

import java.util.UUID;

/**
 * 玩家统计数据传输对象
 * 用于数据库迁移和跨数据库操作
 */
public class PlayerStatsData {

    private final UUID playerId;
    private final String playerName;
    private long playTime;
    private long lastLoginTime;
    private int kills;
    private int deaths;
    private String nameColor;
    private String messageColor;
    private boolean isMuted;
    private boolean isPosLocked;
    private String lockedWorld;
    private double lockedX;
    private double lockedY;
    private double lockedZ;
    private String title;
    private boolean titleLocked;
    private boolean gameModeLocked;
    private String lockedGameMode;

    public PlayerStatsData(UUID playerId, String playerName) {
        this.playerId = playerId;
        this.playerName = playerName;
        this.playTime = 0;
        this.lastLoginTime = System.currentTimeMillis();
        this.kills = 0;
        this.deaths = 0;
        this.nameColor = "&f";
        this.messageColor = "&7";
        this.isMuted = false;
        this.isPosLocked = false;
        this.lockedWorld = "";
        this.lockedX = 0.0;
        this.lockedY = 0.0;
        this.lockedZ = 0.0;
        this.title = "";
        this.titleLocked = false;
        this.gameModeLocked = false;
        this.lockedGameMode = "";
    }

    // Getters and Setters
    public UUID getPlayerId() { return playerId; }
    public String getPlayerName() { return playerName; }
    public long getPlayTime() { return playTime; }
    public void setPlayTime(long playTime) { this.playTime = playTime; }
    public long getLastLoginTime() { return lastLoginTime; }
    public void setLastLoginTime(long lastLoginTime) { this.lastLoginTime = lastLoginTime; }
    public int getKills() { return kills; }
    public void setKills(int kills) { this.kills = kills; }
    public int getDeaths() { return deaths; }
    public void setDeaths(int deaths) { this.deaths = deaths; }
    public String getNameColor() { return nameColor; }
    public void setNameColor(String nameColor) { this.nameColor = nameColor; }
    public String getMessageColor() { return messageColor; }
    public void setMessageColor(String messageColor) { this.messageColor = messageColor; }
    public boolean isMuted() { return isMuted; }
    public void setMuted(boolean muted) { isMuted = muted; }
    public boolean isPosLocked() { return isPosLocked; }
    public void setPosLocked(boolean posLocked) { isPosLocked = posLocked; }
    public String getLockedWorld() { return lockedWorld; }
    public void setLockedWorld(String lockedWorld) { this.lockedWorld = lockedWorld; }
    public double getLockedX() { return lockedX; }
    public void setLockedX(double lockedX) { this.lockedX = lockedX; }
    public double getLockedY() { return lockedY; }
    public void setLockedY(double lockedY) { this.lockedY = lockedY; }
    public double getLockedZ() { return lockedZ; }
    public void setLockedZ(double lockedZ) { this.lockedZ = lockedZ; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title != null ? title : ""; }
    public boolean isTitleLocked() { return titleLocked; }
    public void setTitleLocked(boolean titleLocked) { this.titleLocked = titleLocked; }
    public boolean isGameModeLocked() { return gameModeLocked; }
    public void setGameModeLocked(boolean gameModeLocked) { this.gameModeLocked = gameModeLocked; }
    public String getLockedGameMode() { return lockedGameMode; }
    public void setLockedGameMode(String lockedGameMode) { this.lockedGameMode = lockedGameMode != null ? lockedGameMode : ""; }
}
