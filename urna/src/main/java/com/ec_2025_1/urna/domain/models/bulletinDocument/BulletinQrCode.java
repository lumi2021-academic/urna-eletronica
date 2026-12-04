package com.ec_2025_1.urna.domain.models.bulletinDocument;

public class BulletinQrCode extends BulletinElement {
    private boolean[][] qrCodeData;

    public BulletinQrCode(boolean[][] qrCodeData) {
        this.qrCodeData = qrCodeData;
    }

    public boolean[][] getQrCodeData() {
        return qrCodeData;
    }
}