package com.ticketflow.catalog.service;

import com.ticketflow.catalog.config.CinemaLayoutTemplateRegistry;
import com.ticketflow.catalog.mapper.CatalogMapper;
import com.ticketflow.catalog.model.*;
import com.ticketflow.catalog.repository.*;
import com.ticketflow.catalog.specification.CatalogSpecifications;
import com.ticketflow.common.dto.*;
import com.ticketflow.common.enums.ScreenFormat;
import com.ticketflow.common.enums.SeatTier;
import com.ticketflow.common.enums.ShowStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class CatalogService {

    private final MovieRepository movieRepository;
    private final EventRepository eventRepository;
    private final TheatreRepository theatreRepository;
    private final ScreenRepository screenRepository;
    private final ScreenSeatRepository screenSeatRepository;
    private final ShowRepository showRepository;
    private final ShowPriceTierRepository showPriceTierRepository;
    private final CatalogMapper catalogMapper;
    private final CinemaLayoutTemplateRegistry layoutRegistry;

    @Transactional(readOnly = true)
    @Cacheable(value = "movies", key = "'all'")
    public List<MovieDto> getAllMovies() {
        log.info("Fetching all movies from PostgreSQL database");
        return movieRepository.findAll().stream()
                .map(catalogMapper::toMovieDto)
                .toList();
    }

    @Transactional(readOnly = true)
    @Cacheable(value = "trending-movies", key = "'trending'")
    public List<MovieDto> getTrendingMovies() {
        log.info("Fetching trending movies from PostgreSQL database");
        return movieRepository.findByIsTrendingTrue().stream()
                .map(catalogMapper::toMovieDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public Optional<MovieDto> getMovieById(Long id) {
        return movieRepository.findById(id).map(catalogMapper::toMovieDto);
    }

    @Transactional(readOnly = true)
    public List<MovieDto> searchMovies(String keyword) {
        return movieRepository.findByTitleContainingIgnoreCase(keyword).stream()
                .map(catalogMapper::toMovieDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<Event> getAllEvents() {
        return eventRepository.findAll();
    }

    @Transactional(readOnly = true)
    public List<Event> getFeaturedEvents() {
        return eventRepository.findByIsFeaturedTrue();
    }

    @Transactional(readOnly = true)
    public Optional<Event> getEventById(Long id) {
        return eventRepository.findById(id);
    }

    @Transactional(readOnly = true)
    @Cacheable(value = "theatres", key = "#city.toLowerCase()")
    public List<TheatreDto> getTheatresByCity(String city) {
        log.info("Fetching theatres in {} from PostgreSQL database", city);
        return theatreRepository.findByCityIgnoreCaseAndIsActiveTrue(city).stream()
                .map(catalogMapper::toTheatreDto)
                .toList();
    }

    @Transactional(readOnly = true)
    @Cacheable(value = "shows", key = "#movieId + '-' + (#city != null ? #city.toLowerCase() : 'all') + '-' + (#date != null ? #date.toString() : 'all')")
    public List<ShowDto> getShowsForMovie(Long movieId, String city, LocalDate date) {
        log.info("Fetching shows for movie={}, city={}, date={} from PostgreSQL database", movieId, city, date);
        List<Show> shows;
        if (city != null && !city.isBlank()) {
            if (date != null) {
                shows = showRepository.findByMovieIdAndCityIgnoreCaseAndShowDateOrderByStartTimeAsc(movieId, city, date);
            } else {
                shows = showRepository.findByMovieIdAndCityIgnoreCaseOrderByStartTimeAsc(movieId, city);
            }
        } else if (date != null) {
            shows = showRepository.findByMovieIdAndShowDate(movieId, date);
        } else {
            shows = showRepository.findByMovieId(movieId);
        }
        return shows.stream().map(catalogMapper::toShowDto).toList();
    }

    @Transactional(readOnly = true)
    public Optional<ShowDto> getShowById(Long showId) {
        return showRepository.findById(showId).map(catalogMapper::toShowDto);
    }

    @Transactional(readOnly = true)
    public Optional<ScreenDto> getScreenById(Long screenId) {
        return screenRepository.findById(screenId).map(catalogMapper::toScreenDto);
    }

    @Transactional(readOnly = true)
    public List<ScreenDto> getScreensByTheatreId(Long theatreId) {
        return screenRepository.findByTheatreId(theatreId).stream()
                .map(catalogMapper::toScreenDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ScreenSeatDto> getScreenSeats(Long screenId) {
        return screenSeatRepository.findByScreenIdOrderByRowOrderAscColIndexAsc(screenId).stream()
                .map(catalogMapper::toScreenSeatDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ShowPriceTierDto> getShowPriceTiers(Long showId) {
        return showPriceTierRepository.findByShowId(showId).stream()
                .map(catalogMapper::toShowPriceTierDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public Page<MovieDto> filterMovies(
            String query,
            String genre,
            String language,
            Boolean trending,
            Pageable pageable) {
        return movieRepository
                .findAll(CatalogSpecifications.movieFilter(query, genre, language, trending), pageable)
                .map(catalogMapper::toMovieDto);
    }

    @Transactional(readOnly = true)
    public Page<ShowDto> filterShows(
            Long movieId,
            Long theatreId,
            String city,
            LocalDate date,
            ScreenFormat format,
            BigDecimal maxPrice,
            Pageable pageable) {
        return showRepository
                .findAll(CatalogSpecifications.showFilter(movieId, theatreId, city, date, format, maxPrice), pageable)
                .map(catalogMapper::toShowDto);
    }

    @Transactional
    @CacheEvict(value = { "movies", "trending-movies" }, allEntries = true)
    public MovieDto saveMovie(Movie movie) {
        if ((movie.getSlug() == null || movie.getSlug().isBlank()) && movie.getTitle() != null) {
            movie.setSlug(movie.getTitle().toLowerCase().replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", ""));
        }
        if (movie.getIsActive() == null) {
            movie.setIsActive(true);
        }
        log.info("Saving movie and evicting movie caches: {}", movie.getTitle());
        return catalogMapper.toMovieDto(movieRepository.save(movie));
    }

    @Transactional
    @CacheEvict(value = { "movies", "trending-movies" }, allEntries = true)
    public Optional<MovieDto> updateMovie(Long id, Movie updated) {
        return movieRepository.findById(id).map(existing -> {
            if (updated.getTitle() != null) existing.setTitle(updated.getTitle());
            if (updated.getSlug() != null) existing.setSlug(updated.getSlug());
            if (updated.getDescription() != null) existing.setDescription(updated.getDescription());
            if (updated.getGenre() != null) existing.setGenre(updated.getGenre());
            if (updated.getLanguage() != null) existing.setLanguage(updated.getLanguage());
            if (updated.getDurationMinutes() != null) existing.setDurationMinutes(updated.getDurationMinutes());
            if (updated.getRating() != null) existing.setRating(updated.getRating());
            if (updated.getCertificate() != null) existing.setCertificate(updated.getCertificate());
            if (updated.getPosterUrl() != null) existing.setPosterUrl(updated.getPosterUrl());
            if (updated.getBackdropUrl() != null) existing.setBackdropUrl(updated.getBackdropUrl());
            if (updated.getTrailerUrl() != null) existing.setTrailerUrl(updated.getTrailerUrl());
            if (updated.getReleaseDate() != null) existing.setReleaseDate(updated.getReleaseDate());
            if (updated.getIsTrending() != null) existing.setIsTrending(updated.getIsTrending());
            if (updated.getIsActive() != null) existing.setIsActive(updated.getIsActive());
            log.info("Updated movie id={} and evicted movie caches", id);
            return catalogMapper.toMovieDto(movieRepository.save(existing));
        });
    }

    @Transactional
    @CacheEvict(value = { "movies", "trending-movies" }, allEntries = true)
    public boolean deactivateMovie(Long id) {
        return movieRepository.findById(id).map(movie -> {
            movie.setIsActive(false);
            movieRepository.save(movie);
            log.info("Deactivated movie id={} and evicted movie caches", id);
            return true;
        }).orElse(false);
    }

    @Transactional
    @CacheEvict(value = "theatres", allEntries = true)
    public TheatreDto saveTheatre(Theatre theatre) {
        if (theatre.getIsActive() == null) theatre.setIsActive(true);
        if (theatre.getTotalScreens() == null) theatre.setTotalScreens(0);
        log.info("Saving theatre {} in {} and evicting theatres cache", theatre.getName(), theatre.getCity());
        return catalogMapper.toTheatreDto(theatreRepository.save(theatre));
    }

    @Transactional
    @CacheEvict(value = "theatres", allEntries = true)
    public Optional<TheatreDto> updateTheatre(Long id, Theatre updated) {
        return theatreRepository.findById(id).map(existing -> {
            if (updated.getName() != null) existing.setName(updated.getName());
            if (updated.getBrand() != null) existing.setBrand(updated.getBrand());
            if (updated.getCity() != null) existing.setCity(updated.getCity());
            if (updated.getLocation() != null) existing.setLocation(updated.getLocation());
            if (updated.getAddress() != null) existing.setAddress(updated.getAddress());
            if (updated.getLatitude() != null) existing.setLatitude(updated.getLatitude());
            if (updated.getLongitude() != null) existing.setLongitude(updated.getLongitude());
            if (updated.getIsActive() != null) existing.setIsActive(updated.getIsActive());
            log.info("Updated theatre id={} and evicted theatres cache", id);
            return catalogMapper.toTheatreDto(theatreRepository.save(existing));
        });
    }

    @Transactional
    @CacheEvict(value = "theatres", allEntries = true)
    public boolean deactivateTheatre(Long id) {
        return theatreRepository.findById(id).map(theatre -> {
            theatre.setIsActive(false);
            theatreRepository.save(theatre);
            log.info("Deactivated theatre id={} and evicted theatres cache", id);
            return true;
        }).orElse(false);
    }

    @Transactional
    @CacheEvict(value = "theatres", allEntries = true)
    public ScreenDto addScreenToTheatre(Long theatreId, Screen screenRequest) {
        Theatre theatre = theatreRepository.findById(theatreId)
                .orElseThrow(() -> new IllegalArgumentException("Theatre not found with id: " + theatreId));

        String layoutCode = screenRequest.getLayoutCode();
        Screen screen;
        List<ScreenSeat> seats;

        if (layoutCode != null && !layoutCode.isBlank()) {
            CinemaLayoutTemplateRegistry.LayoutMetadata meta = layoutRegistry.getMetadata(layoutCode);
            screen = screenRepository.save(Screen.builder()
                    .theatre(theatre)
                    .name(screenRequest.getName())
                    .screenFormat(screenRequest.getScreenFormat() != null ? screenRequest.getScreenFormat() : meta.defaultFormat())
                    .layoutCode(meta.id())
                    .layoutCategory(meta.category())
                    .seatUnit(meta.seatUnit())
                    .totalRows(meta.totalRows())
                    .seatsPerRow(meta.seatsPerRow())
                    .totalCapacity(meta.totalRows() * meta.seatsPerRow())
                    .isActive(true)
                    .build());
            seats = layoutRegistry.buildSeatsForLayout(screen, meta.id());
            screen.setTotalCapacity(seats.size());
            screen = screenRepository.save(screen);
        } else {
            int rows = (screenRequest.getTotalRows() != null && screenRequest.getTotalRows() > 0) ? screenRequest.getTotalRows() : 8;
            int cols = (screenRequest.getSeatsPerRow() != null && screenRequest.getSeatsPerRow() > 0) ? screenRequest.getSeatsPerRow() : 12;

            screen = screenRepository.save(Screen.builder()
                    .theatre(theatre)
                    .name(screenRequest.getName())
                    .screenFormat(screenRequest.getScreenFormat() != null ? screenRequest.getScreenFormat() : ScreenFormat.REGULAR_2D)
                    .seatUnit(screenRequest.getSeatUnit() != null ? screenRequest.getSeatUnit() : "seat")
                    .totalRows(rows)
                    .seatsPerRow(cols)
                    .totalCapacity(rows * cols)
                    .isActive(true)
                    .build());

            seats = new ArrayList<>();
            for (int r = 0; r < rows; r++) {
                String rowName = String.valueOf((char) ('A' + r));
                SeatTier tier = (r < 2) ? SeatTier.SILVER : (r < 6 ? SeatTier.GOLD : SeatTier.PLATINUM);
                String tierLabel = (r < 2) ? "Classic" : (r < 6 ? "Prime" : "Recliner");
                for (int c = 1; c <= cols; c++) {
                    boolean isAccessible = (r == 0 && (c == 1 || c == cols));
                    seats.add(ScreenSeat.builder()
                            .screen(screen)
                            .seatNumber(rowName + c)
                            .rowName(rowName)
                            .rowOrder(r + 1)
                            .colIndex(c)
                            .defaultTier(tier)
                            .tierLabel(tierLabel)
                            .seatWidth(tier == SeatTier.PLATINUM ? 1.5 : 1.0)
                            .levelName("Main")
                            .hasWalkwayAfter(false)
                            .isAccessible(isAccessible)
                            .build());
                }
            }
        }
        screenSeatRepository.saveAll(seats);

        theatre.setTotalScreens((theatre.getTotalScreens() != null ? theatre.getTotalScreens() : 0) + 1);
        theatreRepository.save(theatre);

        log.info("Added screen '{}' (layout={}, capacity={}) to theatre id={}", screen.getName(), screen.getLayoutCode(), screen.getTotalCapacity(), theatreId);
        return catalogMapper.toScreenDto(screen);
    }

    @Transactional
    @CacheEvict(value = "shows", allEntries = true)
    public ShowDto saveShow(Show show) {
        if (show.getMovieTitle() == null && show.getMovieId() != null) {
            movieRepository.findById(show.getMovieId()).ifPresent(m -> show.setMovieTitle(m.getTitle()));
        }
        if ((show.getTheatreName() == null || show.getCity() == null) && show.getTheatreId() != null) {
            theatreRepository.findById(show.getTheatreId()).ifPresent(t -> {
                if (show.getTheatreName() == null) show.setTheatreName(t.getName());
                if (show.getCity() == null) show.setCity(t.getCity());
            });
        }
        if (show.getScreenName() == null && show.getScreenId() != null) {
            screenRepository.findById(show.getScreenId()).ifPresent(s -> {
                show.setScreenName(s.getName());
                if (s.getScreenFormat() != null
                        && (show.getScreenFormat() == null || show.getScreenFormat() == ScreenFormat.REGULAR_2D)) {
                    show.setScreenFormat(s.getScreenFormat());
                }
            });
        }
        if (show.getStatus() == null) {
            show.setStatus(ShowStatus.OPEN);
        }

        Show savedShow = showRepository.save(show);

        // Auto-generate tiered pricing if none supplied
        if ((savedShow.getPriceTiers() == null || savedShow.getPriceTiers().isEmpty()) && savedShow.getBasePrice() != null) {
            BigDecimal base = savedShow.getBasePrice();
            List<ShowPriceTier> tiers = List.of(
                    ShowPriceTier.builder().show(savedShow).tier(SeatTier.SILVER).price(base.multiply(new BigDecimal("0.75")).setScale(2, RoundingMode.HALF_UP)).build(),
                    ShowPriceTier.builder().show(savedShow).tier(SeatTier.GOLD).price(base).build(),
                    ShowPriceTier.builder().show(savedShow).tier(SeatTier.PLATINUM).price(base.multiply(new BigDecimal("1.40")).setScale(2, RoundingMode.HALF_UP)).build()
            );
            showPriceTierRepository.saveAll(tiers);
            savedShow.setPriceTiers(tiers);
        }

        log.info("Saving show and evicting show cache: {} at {}", savedShow.getMovieTitle(), savedShow.getStartTime());
        return catalogMapper.toShowDto(savedShow);
    }

    @Transactional
    @CacheEvict(value = "shows", allEntries = true)
    public Optional<ShowDto> updateShow(Long id, Show updated) {
        return showRepository.findById(id).map(existing -> {
            if (updated.getShowDate() != null) existing.setShowDate(updated.getShowDate());
            if (updated.getStartTime() != null) existing.setStartTime(updated.getStartTime());
            if (updated.getEndTime() != null) existing.setEndTime(updated.getEndTime());
            if (updated.getBasePrice() != null) existing.setBasePrice(updated.getBasePrice());
            if (updated.getSoundExperience() != null) existing.setSoundExperience(updated.getSoundExperience());
            if (updated.getScreenFormat() != null) existing.setScreenFormat(updated.getScreenFormat());
            if (updated.getStatus() != null) existing.setStatus(updated.getStatus());
            log.info("Updated show id={} and evicted shows cache", id);
            return catalogMapper.toShowDto(showRepository.save(existing));
        });
    }

    @Transactional
    @CacheEvict(value = "shows", allEntries = true)
    public boolean cancelShow(Long id) {
        return showRepository.findById(id).map(show -> {
            show.setStatus(ShowStatus.CANCELLED);
            showRepository.save(show);
            log.info("Cancelled show id={} and evicted shows cache", id);
            return true;
        }).orElse(false);
    }
}
