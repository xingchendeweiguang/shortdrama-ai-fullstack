package com.shortdrama.dto;

import java.util.List;

public record QueryRouteResult(
        String intent,
        boolean needRag,
        List<String> subQueries) {

}
