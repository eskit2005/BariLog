package com.barilog.dtos.response;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * What the security guard sees after entering a correct code: confirmation, flat and floor only.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class GuestVerificationResponse {
    private String message;
    private String unitNumber;
    private Integer floorNumber;
}
