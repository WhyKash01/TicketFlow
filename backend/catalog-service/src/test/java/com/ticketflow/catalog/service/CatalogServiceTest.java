package com.ticketflow.catalog.service;

import com.ticketflow.catalog.config.CinemaLayoutTemplateRegistry;
import com.ticketflow.catalog.mapper.CatalogMapper;
import com.ticketflow.catalog.model.*;
import com.ticketflow.catalog.repository.*;
import com.ticketflow.common.dto.*;
import com.ticketflow.common.enums.ScreenFormat;
import com.ticketflow.common.enums.SeatTier;
import com.ticketflow.common.enums.ShowStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CatalogServiceTest {

    @Mock private MovieRepository movieRepository;
    @Mock private EventRepository eventRepository;
    @Mock private TheatreRepository theatreRepository;
    @Mock private ScreenRepository screenRepository;
    @Mock private ScreenSeatRepository screenSeatRepository;
    @Mock private ShowRepository showRepository;
    @Mock private ShowPriceTierRepository showPriceTierRepository;

    private CatalogService catalogService;

    @BeforeEach
    void setUp() {
        catalogService = new CatalogService(
                movieRepository,
                eventRepository,
                theatreRepository,
                screenRepository,
                screenSeatRepository,
                showRepository,
                showPriceTierRepository,
                new CatalogMapper(),
                new CinemaLayoutTemplateRegistry()
        );
    }

    @Test
    @DisplayName("saveMovie auto-generates slug and defaults isActive to true")
    void testSaveMovieGeneratesSlug() {
        Movie input = Movie.builder().title("Dune: Part Two").genre("Sci-Fi").build();
        when(movieRepository.save(any(Movie.class))).thenAnswer(inv -> {
            Movie m = inv.getArgument(0);
            m.setId(1L);
            return m;
        });

        MovieDto result = catalogService.saveMovie(input);

        assertThat(result.getId()).isEqualTo(1L);
        assertThat(result.getSlug()).isEqualTo("dune-part-two");
        assertThat(result.getIsActive()).isTrue();
    }

    @Test
    @DisplayName("deactivateMovie soft-deletes movie by setting isActive=false")
    void testDeactivateMovie() {
        Movie movie = Movie.builder().id(10L).title("Test").isActive(true).build();
        when(movieRepository.findById(10L)).thenReturn(Optional.of(movie));

        boolean deleted = catalogService.deactivateMovie(10L);

        assertThat(deleted).isTrue();
        assertThat(movie.getIsActive()).isFalse();
        verify(movieRepository).save(movie);
    }

    @Test
    @DisplayName("getTheatresByCity maps Theatre and Screen entities into DTOs")
    void testGetTheatresByCityMapsDtos() {
        Theatre theatre = Theatre.builder().id(5L).name("PVR IMAX").brand("PVR").city("Mumbai").totalScreens(1).build();
        Screen screen = Screen.builder().id(50L).theatre(theatre).name("Audi 1").screenFormat(ScreenFormat.IMAX_3D).totalRows(8).seatsPerRow(12).totalCapacity(96).build();
        theatre.setScreens(List.of(screen));

        when(theatreRepository.findByCityIgnoreCaseAndIsActiveTrue("Mumbai")).thenReturn(List.of(theatre));

        List<TheatreDto> dtos = catalogService.getTheatresByCity("Mumbai");

        assertThat(dtos).hasSize(1);
        assertThat(dtos.get(0).getScreens()).hasSize(1);
        assertThat(dtos.get(0).getScreens().get(0).getScreenFormat()).isEqualTo(ScreenFormat.IMAX_3D);
    }

    @Test
    @DisplayName("addScreenToTheatre creates 96 ScreenSeats (8x12) with tiered seating and updates totalScreens")
    void testAddScreenToTheatreGeneratesSeats() {
        Theatre theatre = Theatre.builder().id(1L).name("INOX").city("Mumbai").totalScreens(1).build();
        when(theatreRepository.findById(1L)).thenReturn(Optional.of(theatre));
        when(screenRepository.save(any(Screen.class))).thenAnswer(inv -> {
            Screen s = inv.getArgument(0);
            s.setId(99L);
            return s;
        });

        ScreenDto dto = catalogService.addScreenToTheatre(1L, Screen.builder()
                .name("Audi 2")
                .screenFormat(ScreenFormat.DOLBY_ATMOS)
                .build());

        assertThat(dto.getId()).isEqualTo(99L);
        assertThat(dto.getTotalCapacity()).isEqualTo(96);
        assertThat(theatre.getTotalScreens()).isEqualTo(2);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<ScreenSeat>> seatsCaptor = ArgumentCaptor.forClass(List.class);
        verify(screenSeatRepository).saveAll(seatsCaptor.capture());
        List<ScreenSeat> generatedSeats = seatsCaptor.getValue();
        assertThat(generatedSeats).hasSize(96);
        assertThat(generatedSeats.get(0).getDefaultTier()).isEqualTo(SeatTier.SILVER);
        assertThat(generatedSeats.get(0).getIsAccessible()).isTrue();
    }

    @Test
    @DisplayName("saveShow enriches metadata from Movie/Theatre/Screen and generates 3 ShowPriceTiers")
    void testSaveShowEnrichesAndGeneratesPriceTiers() {
        Movie movie = Movie.builder().id(1L).title("Oppenheimer").build();
        Theatre theatre = Theatre.builder().id(2L).name("PVR Icon").city("Mumbai").build();
        Screen screen = Screen.builder().id(3L).name("Audi 1").screenFormat(ScreenFormat.IMAX_3D).build();

        when(movieRepository.findById(1L)).thenReturn(Optional.of(movie));
        when(theatreRepository.findById(2L)).thenReturn(Optional.of(theatre));
        when(screenRepository.findById(3L)).thenReturn(Optional.of(screen));
        when(showRepository.save(any(Show.class))).thenAnswer(inv -> {
            Show s = inv.getArgument(0);
            s.setId(77L);
            return s;
        });

        ShowDto result = catalogService.saveShow(Show.builder()
                .movieId(1L)
                .theatreId(2L)
                .screenId(3L)
                .showDate(LocalDate.now())
                .startTime(LocalTime.of(19, 0))
                .basePrice(new BigDecimal("400.00"))
                .build());

        assertThat(result.getId()).isEqualTo(77L);
        assertThat(result.getMovieTitle()).isEqualTo("Oppenheimer");
        assertThat(result.getTheatreName()).isEqualTo("PVR Icon");
        assertThat(result.getCity()).isEqualTo("Mumbai");
        assertThat(result.getScreenFormat()).isEqualTo(ScreenFormat.IMAX_3D);
        assertThat(result.getStatus()).isEqualTo(ShowStatus.OPEN);
        assertThat(result.getPriceTiers()).hasSize(3);
        verify(showPriceTierRepository).saveAll(any());
    }
}
