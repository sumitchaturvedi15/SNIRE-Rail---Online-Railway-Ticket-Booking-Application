package com.railwayBooking.DTO;

public class TatkalWindowStatusDTO {

    private boolean open;
    private String statusLabel; // OPEN, NOT_YET_OPEN, CLOSED
    private String message;
    private String coachClass;
    private String opensAt;
    private String closesAt;
    private String serverTime;
    private int tatkalAvailable;
    private int tatkalQuota;

    public boolean isOpen() {
        return open;
    }

    public void setOpen(boolean open) {
        this.open = open;
    }

    public String getStatusLabel() {
        return statusLabel;
    }

    public void setStatusLabel(String statusLabel) {
        this.statusLabel = statusLabel;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public String getCoachClass() {
        return coachClass;
    }

    public void setCoachClass(String coachClass) {
        this.coachClass = coachClass;
    }

    public String getOpensAt() {
        return opensAt;
    }

    public void setOpensAt(String opensAt) {
        this.opensAt = opensAt;
    }

    public String getClosesAt() {
        return closesAt;
    }

    public void setClosesAt(String closesAt) {
        this.closesAt = closesAt;
    }

    public String getServerTime() {
        return serverTime;
    }

    public void setServerTime(String serverTime) {
        this.serverTime = serverTime;
    }

    public int getTatkalAvailable() {
        return tatkalAvailable;
    }

    public void setTatkalAvailable(int tatkalAvailable) {
        this.tatkalAvailable = tatkalAvailable;
    }

    public int getTatkalQuota() {
        return tatkalQuota;
    }

    public void setTatkalQuota(int tatkalQuota) {
        this.tatkalQuota = tatkalQuota;
    }
}
