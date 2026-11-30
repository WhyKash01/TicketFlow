package com.ticketflow.booking.mapper;

import com.ticketflow.booking.model.Booking;
import com.ticketflow.booking.model.BookingItem;
import com.ticketflow.common.dto.BookingItemDto;
import com.ticketflow.common.dto.BookingResponse;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;

@Component
public class BookingMapper {

    public BookingItemDto toItemDto(BookingItem item) {
        if (item == null) return null;
        return BookingItemDto.builder()
                .id(item.getId())
                .showSeatId(item.getShowSeatId())
                .seatNumber(item.getSeatNumber())
                .rowName(item.getRowName())
                .colIndex(item.getColIndex())
                .tier(item.getTier())
                .price(item.getPrice())
                .build();
    }

    public BookingResponse toResponse(Booking b, String message) {
        if (b == null) return null;
        List<BookingItemDto> itemDtos = b.getItems() != null
                ? b.getItems().stream().map(this::toItemDto).toList()
                : Collections.emptyList();

        return BookingResponse.builder()
                .bookingId(b.getBookingId())
                .bookingReference(b.getBookingReference())
                .userId(b.getUserId())
                .showId(b.getShowId())
                .movieTitle(b.getMovieTitle())
                .theatreName(b.getTheatreName())
                .screenName(b.getScreenName())
                .showTime(b.getShowTime())
                .seatNumbers(b.getSeatNumbers())
                .items(itemDtos)
                .basePrice(b.getBasePrice())
                .convenienceFee(b.getConvenienceFee())
                .taxes(b.getTaxes())
                .totalAmount(b.getTotalAmount())
                .status(b.getStatus())
                .paymentTransactionId(b.getPaymentTransactionId())
                .qrCodePayload(b.getQrCodePayload())
                .expiresAt(b.getExpiresAt())
                .createdAt(b.getCreatedAt())
                .message(message)
                .build();
    }
}
