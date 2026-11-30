package com.ticketflow.catalog.mapper;

import com.ticketflow.catalog.model.*;
import com.ticketflow.common.dto.*;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;

@Component
public class CatalogMapper {

    public MovieDto toMovieDto(Movie movie) {
        if (movie == null) return null;
        return MovieDto.builder()
                .id(movie.getId())
                .title(movie.getTitle())
                .slug(movie.getSlug())
                .description(movie.getDescription())
                .genre(movie.getGenre())
                .language(movie.getLanguage())
                .durationMinutes(movie.getDurationMinutes())
                .rating(movie.getRating())
                .certificate(movie.getCertificate())
                .posterUrl(movie.getPosterUrl())
                .backdropUrl(movie.getBackdropUrl())
                .trailerUrl(movie.getTrailerUrl())
                .releaseDate(movie.getReleaseDate())
                .isTrending(movie.getIsTrending())
                .isActive(movie.getIsActive())
                .build();
    }

    public ScreenDto toScreenDto(Screen screen) {
        if (screen == null) return null;
        return ScreenDto.builder()
                .id(screen.getId())
                .theatreId(screen.getTheatre() != null ? screen.getTheatre().getId() : null)
                .name(screen.getName())
                .screenFormat(screen.getScreenFormat())
                .layoutCode(screen.getLayoutCode())
                .layoutCategory(screen.getLayoutCategory())
                .seatUnit(screen.getSeatUnit())
                .totalRows(screen.getTotalRows())
                .seatsPerRow(screen.getSeatsPerRow())
                .totalCapacity(screen.getTotalCapacity())
                .isActive(screen.getIsActive())
                .build();
    }

    public TheatreDto toTheatreDto(Theatre theatre) {
        if (theatre == null) return null;
        List<ScreenDto> screenDtos = theatre.getScreens() != null
                ? theatre.getScreens().stream().map(this::toScreenDto).toList()
                : Collections.emptyList();

        return TheatreDto.builder()
                .id(theatre.getId())
                .name(theatre.getName())
                .brand(theatre.getBrand())
                .city(theatre.getCity())
                .location(theatre.getLocation())
                .address(theatre.getAddress())
                .latitude(theatre.getLatitude())
                .longitude(theatre.getLongitude())
                .totalScreens(theatre.getTotalScreens())
                .isActive(theatre.getIsActive())
                .screens(screenDtos)
                .build();
    }

    public ScreenSeatDto toScreenSeatDto(ScreenSeat seat) {
        if (seat == null) return null;
        return ScreenSeatDto.builder()
                .id(seat.getId())
                .screenId(seat.getScreen() != null ? seat.getScreen().getId() : null)
                .seatNumber(seat.getSeatNumber())
                .rowName(seat.getRowName())
                .rowOrder(seat.getRowOrder())
                .colIndex(seat.getColIndex())
                .defaultTier(seat.getDefaultTier())
                .tierLabel(seat.getTierLabel())
                .seatWidth(seat.getSeatWidth())
                .levelName(seat.getLevelName())
                .hasWalkwayAfter(seat.getHasWalkwayAfter())
                .isAccessible(seat.getIsAccessible())
                .build();
    }

    public ShowPriceTierDto toShowPriceTierDto(ShowPriceTier tier) {
        if (tier == null) return null;
        return ShowPriceTierDto.builder()
                .id(tier.getId())
                .tier(tier.getTier())
                .price(tier.getPrice())
                .build();
    }

    public ShowDto toShowDto(Show show) {
        if (show == null) return null;
        List<ShowPriceTierDto> tierDtos = show.getPriceTiers() != null
                ? show.getPriceTiers().stream().map(this::toShowPriceTierDto).toList()
                : Collections.emptyList();

        return ShowDto.builder()
                .id(show.getId())
                .movieId(show.getMovieId())
                .eventId(show.getEventId())
                .theatreId(show.getTheatreId())
                .screenId(show.getScreenId())
                .movieTitle(show.getMovieTitle())
                .theatreName(show.getTheatreName())
                .screenName(show.getScreenName())
                .city(show.getCity())
                .showDate(show.getShowDate())
                .startTime(show.getStartTime())
                .endTime(show.getEndTime())
                .soundExperience(show.getSoundExperience())
                .screenFormat(show.getScreenFormat())
                .basePrice(show.getBasePrice())
                .status(show.getStatus())
                .priceTiers(tierDtos)
                .build();
    }
}
