package com.shortdrama.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public class CreateDramaRequest {

    @NotBlank(message = "短剧标题不能为空")
    private String title;

    @NotNull(message = "集数不能为空")
    @Min(value = 1, message = "集数至少为1")
    private Integer episodeCount;

    public void setEpisodeCount(Integer episodeCount) {
        this.episodeCount = episodeCount;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public Integer getEpisodeCount() {
        return episodeCount;
    }

    public String getTitle() {
        return title;
    }
}
