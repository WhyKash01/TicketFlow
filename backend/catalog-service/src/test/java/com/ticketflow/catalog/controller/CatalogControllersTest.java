package com.ticketflow.catalog.controller;

import com.ticketflow.catalog.config.CinemaLayoutTemplateRegistry;
import com.ticketflow.catalog.service.CatalogService;
import com.ticketflow.common.dto.MovieDto;
import com.ticketflow.common.dto.ScreenDto;
import com.ticketflow.common.dto.ShowDto;
import com.ticketflow.common.enums.ScreenFormat;
import com.ticketflow.common.enums.ShowStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = {MovieController.class, TheatreController.class, ShowController.class})
class CatalogControllersTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private CatalogService catalogService;

    @MockBean
    private CinemaLayoutTemplateRegistry layoutRegistry;

    @Test
    @DisplayName("GET /api/catalog/movies returns MovieDto list")
    void testGetAllMovies() throws Exception {
        MovieDto m1 = MovieDto.builder().id(1L).title("Dune: Part Two").genre("Sci-Fi").rating(8.8).build();
        when(catalogService.getAllMovies()).thenReturn(List.of(m1));

        mockMvc.perform(get("/api/catalog/movies"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].title", is("Dune: Part Two")));
    }

    @Test
    @DisplayName("GET /api/catalog/movies/{id} returns 404 when movie missing")
    void testGetMovieNotFound() throws Exception {
        when(catalogService.getMovieById(999L)).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/catalog/movies/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success", is(false)));
    }

    @Test
    @DisplayName("GET /api/catalog/movies/filter returns paginated MovieDto results")
    void testFilterMovies() throws Exception {
        MovieDto m1 = MovieDto.builder().id(1L).title("Interstellar").genre("Sci-Fi / Drama").language("English").build();
        when(catalogService.filterMovies(eq(null), eq("Sci-Fi"), eq("English"), eq(null), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(m1)));

        mockMvc.perform(get("/api/catalog/movies/filter")
                        .param("genre", "Sci-Fi")
                        .param("language", "English")
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.data.content", hasSize(1)))
                .andExpect(jsonPath("$.data.content[0].title", is("Interstellar")));
    }

    @Test
    @DisplayName("DELETE /api/catalog/movies/{id} returns 200 when deactivated")
    void testDeactivateMovie() throws Exception {
        when(catalogService.deactivateMovie(1L)).thenReturn(true);

        mockMvc.perform(delete("/api/catalog/movies/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.data", is(true)));
    }

    @Test
    @DisplayName("POST /api/catalog/theatres/{id}/screens creates screen and returns 404 if theatre missing")
    void testAddScreenToTheatre() throws Exception {
        ScreenDto created = ScreenDto.builder().id(10L).theatreId(1L).name("Audi 3").totalCapacity(96).build();
        when(catalogService.addScreenToTheatre(eq(1L), any())).thenReturn(created);
        when(catalogService.addScreenToTheatre(eq(99L), any())).thenThrow(new IllegalArgumentException("Theatre not found"));

        mockMvc.perform(post("/api/catalog/theatres/1/screens")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Audi 3\",\"screenFormat\":\"IMAX_3D\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalCapacity", is(96)));

        mockMvc.perform(post("/api/catalog/theatres/99/screens")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Audi 3\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success", is(false)));
    }

    @Test
    @DisplayName("GET /api/catalog/shows/filter filters by city and ScreenFormat")
    void testFilterShows() throws Exception {
        ShowDto show = ShowDto.builder()
                .id(5L)
                .movieTitle("Dune: Part Two")
                .city("Mumbai")
                .screenFormat(ScreenFormat.IMAX_3D)
                .showDate(LocalDate.of(2026, 11, 30))
                .startTime(LocalTime.of(19, 0))
                .basePrice(new BigDecimal("550.00"))
                .status(ShowStatus.OPEN)
                .build();
        when(catalogService.filterShows(eq(null), eq(null), eq("Mumbai"), eq(null), eq(ScreenFormat.IMAX_3D), eq(null), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(show)));

        mockMvc.perform(get("/api/catalog/shows/filter")
                        .param("city", "Mumbai")
                        .param("format", "IMAX_3D"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content", hasSize(1)))
                .andExpect(jsonPath("$.data.content[0].screenFormat", is("IMAX_3D")));
    }

    @Test
    @DisplayName("DELETE /api/catalog/shows/{id} cancels show")
    void testCancelShow() throws Exception {
        when(catalogService.cancelShow(5L)).thenReturn(true);

        mockMvc.perform(delete("/api/catalog/shows/5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)));
    }
}
