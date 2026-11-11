package com.whatsapp.ota;

public class UpdateInfo {
    private String version;
    private String downloadUrl;
    private String releaseNotes;
    private String size;

    public UpdateInfo(String version, String downloadUrl, String releaseNotes, String size) {
        this.version = version;
        this.downloadUrl = downloadUrl;
        this.releaseNotes = releaseNotes;
        this.size = size;
    }

    public String getVersion() {
        return version;
    }

    public String getDownloadUrl() {
        return downloadUrl;
    }

    public String getReleaseNotes() {
        return releaseNotes;
    }

    public String getSize() {
        return size;
    }
}
