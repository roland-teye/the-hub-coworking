package com.amalitech.hub.persistence;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.amalitech.hub.model.Booking;
import com.amalitech.hub.model.BookingStatus;
import com.amalitech.hub.model.NewBooking;

class JdbcBookingDaoTest {

    /** Nii Armah holds Room A at this hour in the seed data (export row 44). */
    private static final LocalDateTime NIIS_HOUR = LocalDateTime.of(2025, 2, 20, 11, 0);
    private static final LocalDateTime FREE_BOOKING_HOUR = LocalDateTime.of(2025, 2, 28, 9, 0);
    private static final long UNKNOWN_STAFF_ID = 999_999;
    private static final int ZAINABS_SEEDED_BOOKINGS = 6;

    private BookingDao bookingDao;
    private long zainabId;
    private long roomA;
    private long staffId;

    @BeforeEach
    void startFromSeedData() {
        TestDatabase.rebuild();
        bookingDao = new JdbcBookingDao(TestDatabase.dataSource());
        zainabId = TestDatabase.memberId("zainab@sahelfoods.com");
        roomA = TestDatabase.resourceId("Room A");
        staffId = TestDatabase.managerStaffId();
    }

    @Test
    void createdBookingIsActiveAndCanBeReadBack() {
        Booking created = bookRoomA(FREE_BOOKING_HOUR, FREE_BOOKING_HOUR.plusHours(2));

        assertAll(
                () -> assertEquals(BookingStatus.ACTIVE, created.status()),
                () -> assertEquals(created, bookingDao.findById(created.id()).orElseThrow()));
    }

    @Test
    void findByMemberListsTheMembersSeededBookings() {
        assertEquals(ZAINABS_SEEDED_BOOKINGS, bookingDao.findByMember(zainabId).size());
    }

    @Test
    void sameRoomAndHourIsRefusedAsDoubleBooking() {
        assertThrows(BookingConflictException.class,
                () -> bookRoomA(NIIS_HOUR, NIIS_HOUR.plusHours(1)));
    }

    @Test
    void partlyOverlappingBookingIsRefused() {
        assertThrows(BookingConflictException.class,
                () -> bookRoomA(NIIS_HOUR.minusHours(1), NIIS_HOUR.plusHours(1)));
    }

    @Test
    void backToBackBookingIsAccepted() {
        Booking afterNii = bookRoomA(NIIS_HOUR.plusHours(1), NIIS_HOUR.plusHours(2));

        assertEquals(BookingStatus.ACTIVE, afterNii.status());
    }

    @Test
    void bookingNotOnTheHourIsRefused() {
        BookingRuleException error = assertThrows(BookingRuleException.class,
                () -> bookRoomA(FREE_BOOKING_HOUR.plusMinutes(30), FREE_BOOKING_HOUR.plusHours(1)));

        assertTrue(error.getMessage().contains("booking_starts_on_the_hour"));
    }

    @Test
    void cancellingFreesTheHourForSomeoneElse() {
        Booking first = bookRoomA(FREE_BOOKING_HOUR, FREE_BOOKING_HOUR.plusHours(1));

        assertTrue(bookingDao.cancel(first.id(), staffId));
        Booking second = bookRoomA(FREE_BOOKING_HOUR, FREE_BOOKING_HOUR.plusHours(1));

        assertEquals(BookingStatus.ACTIVE, second.status());
    }

    @Test
    void cancelledBookingIsKeptWithItsCancellationTime() {
        Booking booked = bookRoomA(FREE_BOOKING_HOUR, FREE_BOOKING_HOUR.plusHours(1));
        bookingDao.cancel(booked.id(), staffId);

        Booking cancelled = bookingDao.findById(booked.id()).orElseThrow();

        assertAll(
                () -> assertEquals(BookingStatus.CANCELLED, cancelled.status()),
                () -> assertNotNull(cancelled.cancelledAt()));
    }

    @Test
    void cancellingTwiceReturnsFalse() {
        Booking booked = bookRoomA(FREE_BOOKING_HOUR, FREE_BOOKING_HOUR.plusHours(1));
        bookingDao.cancel(booked.id(), staffId);

        assertFalse(bookingDao.cancel(booked.id(), staffId));
    }

    @Test
    void updateMovesTheBooking() {
        Booking booked = bookRoomA(FREE_BOOKING_HOUR, FREE_BOOKING_HOUR.plusHours(1));

        assertTrue(bookingDao.update(movedTo(booked, FREE_BOOKING_HOUR.plusHours(4)), staffId));
        assertEquals(FREE_BOOKING_HOUR.plusHours(4),
                bookingDao.findById(booked.id()).orElseThrow().startsAt());
    }

    @Test
    void updateOntoATakenHourIsRefused() {
        Booking booked = bookRoomA(FREE_BOOKING_HOUR, FREE_BOOKING_HOUR.plusHours(1));

        assertThrows(BookingConflictException.class,
                () -> bookingDao.update(movedTo(booked, NIIS_HOUR), staffId));
    }

    @Test
    void cancelledBookingCannotBeUpdated() {
        Booking booked = bookRoomA(FREE_BOOKING_HOUR, FREE_BOOKING_HOUR.plusHours(1));
        bookingDao.cancel(booked.id(), staffId);

        assertFalse(bookingDao.update(movedTo(booked, FREE_BOOKING_HOUR.plusHours(4)), staffId));
    }

    @Test
    void everyChangeIsAuditedUnderTheActingStaffMember() {
        Booking booked = bookRoomA(FREE_BOOKING_HOUR, FREE_BOOKING_HOUR.plusHours(1));
        bookingDao.update(movedTo(booked, FREE_BOOKING_HOUR.plusHours(4)), staffId);
        bookingDao.cancel(booked.id(), staffId);

        assertEquals(3, TestDatabase.auditEntryCount("booking", booked.id(), staffId));
    }

    @Test
    void changeByUnknownStaffMemberIsRefusedAndNotSaved() {
        NewBooking booking = new NewBooking(
            zainabId,
            roomA,
            FREE_BOOKING_HOUR,
            FREE_BOOKING_HOUR.plusHours(1)
        );

        assertThrows(DataAccessException.class,
                () -> bookingDao.create(booking, UNKNOWN_STAFF_ID));
        assertEquals(ZAINABS_SEEDED_BOOKINGS, bookingDao.findByMember(zainabId).size());
    }

    private Booking bookRoomA(LocalDateTime startsAt, LocalDateTime endsAt) {
        return bookingDao.create(new NewBooking(zainabId, roomA, startsAt, endsAt), staffId);
    }

    private static Booking movedTo(Booking booking, LocalDateTime newStart) {
        return new Booking(booking.id(), booking.memberId(), booking.resourceId(), newStart,
                newStart.plusHours(1), booking.status(), booking.cancelledAt(),
                booking.createdAt());
    }
}
