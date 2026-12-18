package top.mcocet.orcak.util;

import java.util.UUID;

public class PlayerStats {
    
    private final UUID playerId;
    private final String playerName;
    private volatile long playTime; // 游玩时间（秒）
    private volatile long lastLoginTime; // 上次登录时间（时间戳）
    private volatile int kills; // 击杀数量
    private volatile int deaths; // 被击杀数量
    private volatile String nameColor; // 玩家名字颜色
    private volatile String messageColor; // 聊天消息颜色
    private volatile boolean isMuted; // 是否被禁言
    private volatile boolean isPosLocked; // 是否锁定位置
    private volatile String lockedWorld; // 锁定的世界
    private volatile double lockedX; // 锁定的X坐标
    private volatile double lockedY; // 锁定的Y坐标
    private volatile double lockedZ; // 锁定的Z坐标
    private volatile String title; // 玩家称号
    private volatile boolean titleLocked; // 称号是否被锁定
    private volatile boolean gameModeLocked; // 游戏模式是否被锁定
    private volatile String lockedGameMode; // 锁定的游戏模式（GameMode 名称）
    
    public PlayerStats(UUID playerId, String playerName) {
        this.playerId = playerId;
        this.playerName = playerName;
        this.playTime = 0;
        this.lastLoginTime = System.currentTimeMillis();
        this.kills = 0;
        this.deaths = 0;
        this.nameColor = "&f"; // 默认白色
        this.messageColor = "&7"; // 默认灰色
        this.isMuted = false; // 默认不禁言
        this.isPosLocked = false; // 默认不锁定位置
        this.lockedWorld = "";
        this.lockedX = 0.0;
        this.lockedY = 0.0;
        this.lockedZ = 0.0;
        this.title = ""; // 默认无称号
        this.titleLocked = false; // 默认不锁定称号
        this.gameModeLocked = false;
        this.lockedGameMode = "";
    }
    
    public PlayerStats(UUID playerId, String playerName, long playTime, long lastLoginTime, int kills, int deaths) {
        this.playerId = playerId;
        this.playerName = playerName;
        this.playTime = playTime;
        this.lastLoginTime = lastLoginTime;
        this.kills = kills;
        this.deaths = deaths;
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
    
    public PlayerStats(UUID playerId, String playerName, long playTime, long lastLoginTime, int kills, int deaths, String nameColor, String messageColor) {
        this.playerId = playerId;
        this.playerName = playerName;
        this.playTime = playTime;
        this.lastLoginTime = lastLoginTime;
        this.kills = kills;
        this.deaths = deaths;
        this.nameColor = nameColor != null ? nameColor : "&f";
        this.messageColor = messageColor != null ? messageColor : "&7";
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
    
    public PlayerStats(UUID playerId, String playerName, long playTime, long lastLoginTime, int kills, int deaths, String nameColor, String messageColor, boolean isMuted) {
        this.playerId = playerId;
        this.playerName = playerName;
        this.playTime = playTime;
        this.lastLoginTime = lastLoginTime;
        this.kills = kills;
        this.deaths = deaths;
        this.nameColor = nameColor != null ? nameColor : "&f";
        this.messageColor = messageColor != null ? messageColor : "&7";
        this.isMuted = isMuted;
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
    public UUID getPlayerId() {
        return playerId;
    }
    
    public String getPlayerName() {
        return playerName;
    }
    
    public long getPlayTime() {
        return playTime;
    }
    
    public void setPlayTime(long playTime) {
        this.playTime = playTime;
    }
    
    public void addPlayTime(long seconds) {
        this.playTime += seconds;
    }
    
    public long getLastLoginTime() {
        return lastLoginTime;
    }
    
    public void setLastLoginTime(long lastLoginTime) {
        this.lastLoginTime = lastLoginTime;
    }
    
    public int getKills() {
        return kills;
    }
    
    public void setKills(int kills) {
        this.kills = kills;
    }
    
    public void addKill() {
        this.kills++;
    }
    
    public int getDeaths() {
        return deaths;
    }
    
    public void setDeaths(int deaths) {
        this.deaths = deaths;
    }
    
    public void addDeath() {
        this.deaths++;
    }
    
    public String getNameColor() {
        return nameColor;
    }
    
    public void setNameColor(String nameColor) {
        this.nameColor = nameColor;
    }
    
    public String getMessageColor() {
        return messageColor;
    }
    
    public void setMessageColor(String messageColor) {
        this.messageColor = messageColor;
    }
    
    public boolean isMuted() {
        return isMuted;
    }
    
    public void setMuted(boolean muted) {
        this.isMuted = muted;
    }
    
    public boolean isPosLocked() {
        return isPosLocked;
    }
    
    public void setPosLocked(boolean posLocked) {
        this.isPosLocked = posLocked;
    }
    
    public String getLockedWorld() {
        return lockedWorld;
    }
    
    public void setLockedWorld(String lockedWorld) {
        this.lockedWorld = lockedWorld;
    }
    
    public double getLockedX() {
        return lockedX;
    }
    
    public void setLockedX(double lockedX) {
        this.lockedX = lockedX;
    }
    
    public double getLockedY() {
        return lockedY;
    }
    
    public void setLockedY(double lockedY) {
        this.lockedY = lockedY;
    }
    
    public double getLockedZ() {
        return lockedZ;
    }
    
    public void setLockedZ(double lockedZ) {
        this.lockedZ = lockedZ;
    }
    
    public String getTitle() {
        return title;
    }
    
    public void setTitle(String title) {
        this.title = title != null ? title : "";
    }
    
    public boolean isTitleLocked() {
        return titleLocked;
    }
    
    public void setTitleLocked(boolean titleLocked) {
        this.titleLocked = titleLocked;
    }
    
    public boolean isGameModeLocked() {
        return gameModeLocked;
    }
    
    public void setGameModeLocked(boolean gameModeLocked) {
        this.gameModeLocked = gameModeLocked;
    }
    
    public String getLockedGameMode() {
        return lockedGameMode;
    }
    
    public void setLockedGameMode(String lockedGameMode) {
        this.lockedGameMode = lockedGameMode != null ? lockedGameMode : "";
    }
    
    @Override
    public String toString() {
        return String.format("PlayerStats{player=%s, playTime=%ds, kills=%d, deaths=%d}", 
            playerName, playTime, kills, deaths);
    }
}