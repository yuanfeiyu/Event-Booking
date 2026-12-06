package com.campus.activities.activity;

record ActivityMaterials(String submittedLiveUrl, Attachment replacement, boolean removeAttachment) {

    boolean changesAttachment() {
        return replacement != null || removeAttachment;
    }

    String liveUrlToStore() {
        return submittedLiveUrl == null || submittedLiveUrl.isEmpty() ? null : submittedLiveUrl;
    }

    record Attachment(String name, byte[] content) {}
}
