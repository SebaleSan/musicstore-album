package com.duoc.album.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import com.duoc.album.model.Album;

import jakarta.persistence.LockModeType;

public interface AlbumRepository extends JpaRepository<Album, Long> {

    List<Album> findByArtistContainingIgnoreCase(String artist);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<Album> findByIdAlbumIn(Collection<Long> ids);
}
