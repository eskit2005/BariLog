package com.barilog.dtos.response;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Something that happened to the current resident's marketplace items, used for the notification count.
 * type: APPLICATION_RECEIVED, ITEM_BOOKED, APPLICATION_SELECTED, APPLICATION_NOT_SELECTED, ITEM_SOLD,
 *       NEW_TUTOR_REQUEST, NEW_FURNITURE (posted by other residents of my building)
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MarketplaceActivityResponse {
    private String type;
    private Long listingId;
    private String listingTitle;
    private Instant at;
}
