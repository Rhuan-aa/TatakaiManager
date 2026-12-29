package com.tatakai.manager.shared;

import com.tatakai.manager.shared.config.CachedImage;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CachedImageTest {

    @Test
    @DisplayName("Imagem igual tem o mesmo ETag; imagem trocada muda o ETag; o navegador sempre revalida")
    void etag() {
        var a = CachedImage.of("image/png", new byte[]{1, 2}).getHeaders();
        assertThat(a.getETag()).isEqualTo(CachedImage.of("image/png", new byte[]{1, 2}).getHeaders().getETag());
        assertThat(a.getETag()).isNotEqualTo(CachedImage.of("image/png", new byte[]{1, 3}).getHeaders().getETag());
        assertThat(a.getCacheControl()).isEqualTo("no-cache, private");
    }
}
