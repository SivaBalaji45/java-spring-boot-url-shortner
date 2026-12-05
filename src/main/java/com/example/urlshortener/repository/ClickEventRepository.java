package com.example.urlshortener.repository;

import com.example.urlshortener.model.ClickEvent;
import com.example.urlshortener.model.ShortUrl;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ClickEventRepository extends JpaRepository<ClickEvent, Long> {

    List<ClickEvent> findTop10ByShortUrlOrderByClickedAtDesc(ShortUrl shortUrl);

    void deleteByShortUrl(ShortUrl shortUrl);
}
