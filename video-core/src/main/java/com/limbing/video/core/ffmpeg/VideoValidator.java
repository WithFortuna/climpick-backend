package com.limbing.video.core.ffmpeg;

import java.nio.file.Files;
import java.nio.file.Path;

import com.limbing.video.core.failure.VideoProcessingErrorType;
import com.limbing.video.core.failure.VideoProcessingException;

import lombok.extern.slf4j.Slf4j;
import ws.schild.jave.MultimediaObject;
import ws.schild.jave.info.MultimediaInfo;
import ws.schild.jave.info.VideoInfo;

/**
 * [video-core] 다운로드한 원본 영상의 비즈니스 검증.
 *
 * <p>실제 디코딩 가능한 영상인지(비디오 스트림/재생 길이), 크기가 허용 범위인지 확인한다.
 * 위반 시 {@link VideoProcessingErrorType#INVALID_VIDEO} 로 거부한다.
 */
@Slf4j
public class VideoValidator {

    private static final long MIN_SIZE_BYTES = 1024L;                 // 1KB
    private static final long MAX_SIZE_BYTES = 500L * 1024 * 1024;    // 500MB

    public void validate(Path videoFile) {
        try {
            long size = Files.size(videoFile);
            if (size < MIN_SIZE_BYTES || size > MAX_SIZE_BYTES) {
                log.warn("Video size out of range: {} bytes ({})", size, videoFile);
                throw new VideoProcessingException(VideoProcessingErrorType.INVALID_VIDEO);
            }

            MultimediaInfo info = new MultimediaObject(videoFile.toFile()).getInfo();
            VideoInfo video = info.getVideo();
            if (video == null || info.getDuration() <= 0) {
                log.warn("No decodable video stream or non-positive duration: {}", videoFile);
                throw new VideoProcessingException(VideoProcessingErrorType.INVALID_VIDEO);
            }
            log.info("Video probe OK: size={}bytes duration={}ms resolution={} format={}",
                    size, info.getDuration(), video.getSize(), info.getFormat());
        } catch (VideoProcessingException e) {
            throw e;
        } catch (Exception e) {
            // ffprobe 실패 등 = 유효한 영상이 아님
            throw new VideoProcessingException(VideoProcessingErrorType.INVALID_VIDEO, e);
        }
    }
}
