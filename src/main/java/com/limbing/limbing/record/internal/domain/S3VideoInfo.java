package com.limbing.limbing.record.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Embeddable
@NoArgsConstructor
@Getter
public class S3VideoInfo {

	@Column(name = "url", length = 2083)
	private String url;

	private S3VideoInfo(String url) {
		this.url = url;
	}

	public static S3VideoInfo objectKey(String objectKey) {
		return new S3VideoInfo(objectKey);
	}

	public void setVideoUrl(String videoUrl) {
		this.url = videoUrl;
	}

}
