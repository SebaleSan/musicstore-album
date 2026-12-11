package com.duoc.album.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.duoc.album.dto.StockItem;
import com.duoc.album.error.ResourceNotFoundException;
import com.duoc.album.model.Album;
import com.duoc.album.repository.AlbumRepository;

@ExtendWith(MockitoExtension.class)
@DisplayName("AlbumService stock decrease")
class AlbumStockServiceTest {

    @Mock
    private AlbumRepository albumRepository;

    @InjectMocks
    private AlbumService albumService;

    private Album uroboros;
    private Album nil;

    @BeforeEach
    void setUp() {
        uroboros = Album.builder().idAlbum(3L).artist("Dir en grey").title("Uroboros").price(44990L).stock(5).build();
        nil = Album.builder().idAlbum(7L).artist("The Gazette").title("Nil").price(32990L).stock(1).build();
    }

    @AfterEach
    void tearDown() {
        verifyNoMoreInteractions(albumRepository);
    }

    @Test
    @DisplayName("Should decrease the stock of every album and return them")
    void shouldDecreaseStockOfEveryAlbum() {
        given(albumRepository.findByIdAlbumIn(Set.of(3L, 7L))).willReturn(List.of(nil, uroboros));
        given(albumRepository.saveAll(List.of(uroboros, nil))).willReturn(List.of(uroboros, nil));

        List<Album> updated = albumService.decreaseStock(
                List.of(new StockItem(3L, 2), new StockItem(7L, 1)));

        assertEquals(3, uroboros.getStock());
        assertEquals(0, nil.getStock());
        assertEquals(List.of(uroboros, nil), updated);
        then(albumRepository).should().findByIdAlbumIn(Set.of(3L, 7L));
        then(albumRepository).should().saveAll(List.of(uroboros, nil));
    }

    @Test
    @DisplayName("Should add up the quantities of a repeated album")
    void shouldAddUpRepeatedAlbum() {
        given(albumRepository.findByIdAlbumIn(Set.of(3L))).willReturn(List.of(uroboros));
        given(albumRepository.saveAll(List.of(uroboros))).willReturn(List.of(uroboros));

        albumService.decreaseStock(List.of(new StockItem(3L, 2), new StockItem(3L, 3)));

        assertEquals(0, uroboros.getStock());
        then(albumRepository).should().findByIdAlbumIn(Set.of(3L));
        then(albumRepository).should().saveAll(List.of(uroboros));
    }

    @Test
    @DisplayName("Should not decrease any stock when one album is short")
    void shouldNotDecreaseAnyStockWhenOneIsShort() {
        given(albumRepository.findByIdAlbumIn(anyCollection())).willReturn(List.of(uroboros, nil));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> albumService.decreaseStock(List.of(new StockItem(3L, 2), new StockItem(7L, 2))));

        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        assertEquals("Stock insuficiente para Nil: quedan 1", error.getReason());
        assertEquals(5, uroboros.getStock());
        assertEquals(1, nil.getStock());
        then(albumRepository).should().findByIdAlbumIn(anyCollection());
    }

    @Test
    @DisplayName("Should not decrease any stock when an album does not exist")
    void shouldNotDecreaseAnyStockWhenAlbumIsMissing() {
        given(albumRepository.findByIdAlbumIn(anyCollection())).willReturn(List.of(uroboros));

        ResourceNotFoundException error = assertThrows(ResourceNotFoundException.class,
                () -> albumService.decreaseStock(List.of(new StockItem(3L, 1), new StockItem(99L, 1))));

        assertEquals("Álbum no encontrado con id: 99", error.getMessage());
        assertEquals(5, uroboros.getStock());
        then(albumRepository).should().findByIdAlbumIn(anyCollection());
    }
}
