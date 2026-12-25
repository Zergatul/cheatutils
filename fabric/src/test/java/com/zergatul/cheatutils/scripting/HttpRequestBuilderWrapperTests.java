package com.zergatul.cheatutils.scripting;

import com.zergatul.cheatutils.scripting.types.HttpRequestBuilderWrapper;
import com.zergatul.cheatutils.scripting.types.HttpRequestWrapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

public class HttpRequestBuilderWrapperTests {

    @Test
    public void buildsRequestForAbsoluteUrl() {
        HttpRequestWrapper request = new HttpRequestBuilderWrapper().url("https://example.com/path").build();
        assertNotSame(HttpRequestWrapper.INVALID, request);
        assertEquals("https://example.com/path", request.getRequest().uri().toString());
    }

    @ParameterizedTest
    @ValueSource(strings = { "", "example.com", "example.com/path", "/path", "ftp://example.com", "http://", "https:///path", "http://a b" })
    public void invalidUrlCreatesInvalidRequest(String url) {
        assertSame(HttpRequestWrapper.INVALID, new HttpRequestBuilderWrapper().url(url).build());
    }
}
