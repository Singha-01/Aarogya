package com.techiguru.FP.aarogya;

import java.util.List;

public class GroqRequest {
    public String model;
    public List<Message> messages;

    public GroqRequest(String model, List<Message> messages) {
        this.model = model;
        this.messages = messages;
    }

    public static class Message {
        public String role;
        public Object content;

        public Message(String role, Object content) {
            this.role = role;
            this.content = content;
        }
    }

    public static class ContentItem {
        public String type;
        public String text;
        public ImageUrl image_url;

        public ContentItem(String text) {
            this.type = "text";
            this.text = text;
        }

        public ContentItem(String imageUrl, String detail) {
            this.type = "image_url";
            this.image_url = new ImageUrl(imageUrl, detail);
        }

        public static class ImageUrl {
            public String url;
            public String detail;

            public ImageUrl(String url, String detail) {
                this.url = url;
                this.detail = detail;
            }
        }
    }
}