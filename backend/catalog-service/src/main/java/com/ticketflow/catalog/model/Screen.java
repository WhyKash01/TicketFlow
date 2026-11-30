package com.ticketflow.catalog.model;

import com.fasterxml.jackson.annotation.JsonBackReference;
import com.fasterxml.jackson.annotation.JsonManagedReference;
import com.ticketflow.common.enums.ScreenFormat;
import jakarta.persistence.*;
import lombok.*;

import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "screens", indexes = {
        @Index(name = "idx_screen_theatre", columnList = "theatre_id"),
        @Index(name = "idx_screen_layout_code", columnList = "layoutCode")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Screen {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name; // e.g. "Audi 1", "Screen 1 (IMAX Laser)"

    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    @Builder.Default
    private ScreenFormat screenFormat = ScreenFormat.REGULAR_2D;

    @Column(length = 50)
    private String layoutCode; // e.g. "compact_multiplex", "imax", "classic_single_screen"

    @Column(length = 30)
    private String layoutCategory; // multiplex, plf, 4d, luxury, single_screen, drive_in

    @Column(length = 20)
    @Builder.Default
    private String seatUnit = "seat"; // seat | car_bays

    private Integer totalRows;
    private Integer seatsPerRow;
    private Integer totalCapacity;

    @Builder.Default
    private Boolean isActive = true;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "theatre_id", nullable = false)
    @JsonBackReference
    private Theatre theatre;

    @OneToMany(mappedBy = "screen", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    @JsonManagedReference
    @Builder.Default
    private List<ScreenSeat> screenSeats = new ArrayList<>();
}
