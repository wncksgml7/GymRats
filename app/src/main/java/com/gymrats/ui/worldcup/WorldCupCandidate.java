package com.gymrats.ui.worldcup;

public class WorldCupCandidate {
    final String postId;
    final String title;
    final String thumbnailPath;
    final String videoPath;

    public WorldCupCandidate(String postId, String title, String thumbnailPath) {
        this(postId, title, thumbnailPath, null);
    }

    public WorldCupCandidate(String postId, String title, String thumbnailPath, String videoPath) {
        this.postId = postId;
        this.title = title;
        this.thumbnailPath = thumbnailPath;
        this.videoPath = videoPath;
    }
}
