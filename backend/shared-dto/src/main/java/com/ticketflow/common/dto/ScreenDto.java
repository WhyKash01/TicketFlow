package com.ticketflow.common.dto;

import com.ticketflow.common.enums.ScreenFormat;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ScreenDto {
    private Long id;
    private Long theatreId;
    private String name;
    private ScreenFormat screenFormat;
    private String layoutCode;
    private String layoutCategory;
    private String seatUnit;
    private Integer totalRows;
    private Integer seatsPerRow;
    private Integer totalCapacity;
    private Boolean isActive;
}
