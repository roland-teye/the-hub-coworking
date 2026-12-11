package com.amalitech.hub.persistence;

import java.util.List;
import java.util.Optional;

import com.amalitech.hub.model.Booking;
import com.amalitech.hub.model.NewBooking;

public interface BookingDao {

    /**
     * Books a resource.
     *
     * @throws BookingConflictException if the resource is already booked for any of the hours
     * @throws BookingRuleException if the booking breaks another rule, for example it is not
     *         on the hour or the member's plan does not allow it
     */
    Booking create(NewBooking newBooking, long actingStaffId);

    Optional<Booking> findById(long id);

    List<Booking> findByMember(long memberId);

    /**
     * Moves an active booking to another member, resource or time.
     *
     * @return false if there is no active booking with the given id
     * @throws BookingConflictException if the new time clashes with another booking
     * @throws BookingRuleException if the new details break another booking rule
     */
    boolean update(Booking booking, long actingStaffId);

    /**
     * The delete operation for bookings. Bookings are never removed, because they are needed
     * to settle disputes (MODEL.md A-4): cancelling frees the hours and keeps the record.
     *
     * @return false if there is no active booking with the given id
     */
    boolean cancel(long id, long actingStaffId);
}
