package com.duoc.album.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.duoc.album.dto.AlbumRequest;
import com.duoc.album.error.ResourceNotFoundException;
import com.duoc.album.model.Album;
import com.duoc.album.repository.AlbumRepository;

@ExtendWith(MockitoExtension.class)
@DisplayName("AlbumService catalog management")
class AlbumServiceTest {

    private static final AlbumRequest PINK = new AlbumRequest(
            "Boris", "Pink", 2005, "Stoner Rock", 31990L, 69, "boris-pink.jpg");

    @Mock
    private AlbumRepository albumRepository;

    @InjectMocks
    private AlbumService albumService;

    private Album uroboros;

    @BeforeEach
    void setUp() {
        uroboros = Album.builder().idAlbum(3L).artist("Dir en grey").title("Uroboros")
                .year(2008).genre("Metal").price(44990L).stock(5).coverArt("uroboros.jpg").build();
    }

    @Test
    @DisplayName("Should list the whole catalog")
    void shouldListCatalog() {
        given(albumRepository.findAll()).willReturn(List.of(uroboros));

        assertEquals(List.of(uroboros), albumService.findAll());
    }

    @Test
    @DisplayName("Should find an album by id")
    void shouldFindAlbum() {
        given(albumRepository.findById(3L)).willReturn(Optional.of(uroboros));

        assertEquals(uroboros, albumService.findById(3L));
    }

    @Test
    @DisplayName("Should return not found for an unknown album")
    void shouldReturnNotFoundForUnknownAlbum() {
        given(albumRepository.findById(99L)).willReturn(Optional.empty());

        ResourceNotFoundException error = assertThrows(ResourceNotFoundException.class,
                () -> albumService.findById(99L));

        assertEquals("Álbum no encontrado con id: 99", error.getMessage());
    }

    @Test
    @DisplayName("Should create an album with every field of the request")
    void shouldCreateAlbum() {
        given(albumRepository.save(any(Album.class))).willAnswer(call -> {
            Album saved = call.getArgument(0);
            saved.setIdAlbum(10L);
            return saved;
        });

        Album created = albumService.create(PINK);

        ArgumentCaptor<Album> saved = ArgumentCaptor.forClass(Album.class);
        then(albumRepository).should().save(saved.capture());
        assertEquals(10L, created.getIdAlbum());
        assertAlbum(saved.getValue());
    }

    @Test
    @DisplayName("Should overwrite every field of an existing album")
    void shouldUpdateAlbum() {
        given(albumRepository.findById(3L)).willReturn(Optional.of(uroboros));
        given(albumRepository.save(uroboros)).willReturn(uroboros);

        Album updated = albumService.update(3L, PINK);

        assertEquals(3L, updated.getIdAlbum());
        assertAlbum(updated);
    }

    @Test
    @DisplayName("Should not save anything when the album to update does not exist")
    void shouldNotUpdateUnknownAlbum() {
        given(albumRepository.findById(99L)).willReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> albumService.update(99L, PINK));

        then(albumRepository).should(never()).save(any(Album.class));
    }

    @Test
    @DisplayName("Should delete an existing album")
    void shouldDeleteAlbum() {
        given(albumRepository.findById(3L)).willReturn(Optional.of(uroboros));

        albumService.delete(3L);

        then(albumRepository).should().delete(uroboros);
    }

    @Test
    @DisplayName("Should not delete anything when the album does not exist")
    void shouldNotDeleteUnknownAlbum() {
        given(albumRepository.findById(99L)).willReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> albumService.delete(99L));

        then(albumRepository).should(never()).delete(any(Album.class));
    }

    private static void assertAlbum(Album album) {
        assertEquals("Boris", album.getArtist());
        assertEquals("Pink", album.getTitle());
        assertEquals(2005, album.getYear());
        assertEquals("Stoner Rock", album.getGenre());
        assertEquals(31990L, album.getPrice());
        assertEquals(69, album.getStock());
        assertEquals("boris-pink.jpg", album.getCoverArt());
    }
}
