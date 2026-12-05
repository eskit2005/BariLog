package com.barilog.entities;

/**
 * Who a service charge bill is addressed to.
 * RESIDENT is the flat's occupant (tenant when rented, owner when owner-occupied),
 * OWNER is strictly the registered flat owner.
 */
public enum ChargePayer {
    RESIDENT,
    OWNER
}
