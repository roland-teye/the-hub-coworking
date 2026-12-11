package com.amalitech.hub;

import java.time.LocalDate;
import java.time.LocalDateTime;

import javax.sql.DataSource;

import com.amalitech.hub.config.DatabaseConfig;
import com.amalitech.hub.model.Booking;
import com.amalitech.hub.model.Member;
import com.amalitech.hub.model.NewBooking;
import com.amalitech.hub.model.NewMember;
import com.amalitech.hub.persistence.BookingConflictException;
import com.amalitech.hub.persistence.BookingDao;
import com.amalitech.hub.persistence.BookingRuleException;
import com.amalitech.hub.persistence.DuplicateEmailException;
import com.amalitech.hub.persistence.JdbcBookingDao;
import com.amalitech.hub.persistence.JdbcMemberDao;
import com.amalitech.hub.persistence.MemberDao;
import com.amalitech.hub.persistence.MemberHasHistoryException;

public final class HubDemo {

    private static final String STAFF_ID = "1";
    private static final String DEMO_EMAIL = "ama.boateng@example.com";
    private static final LocalDateTime DISPUTED_HOUR = LocalDateTime.of(2025, 2, 20, 11, 0);
    private static final LocalDateTime FREE_BOOKING_HOUR = LocalDateTime.of(2025, 2, 28, 9, 0);

    private final MemberDao memberDao;
    private final BookingDao bookingDao;
    private final long actingStaffId;

    private HubDemo(MemberDao memberDao, BookingDao bookingDao, long actingStaffId) {
        this.memberDao = memberDao;
        this.bookingDao = bookingDao;
        this.actingStaffId = actingStaffId;
    }

    public static void main(String[] args) {
        DataSource dataSource = DatabaseConfig.fromEnvironment().createDataSource();
        HubDemo demo = new HubDemo(new JdbcMemberDao(dataSource),
                new JdbcBookingDao(dataSource), Long.parseLong(STAFF_ID));
        demo.runMemberDemo();
        demo.runBookingDemo();
    }

    private void runMemberDemo() {
        printHeading("Members");
        memberDao.findByEmail(DEMO_EMAIL).ifPresent(leftover -> memberDao.delete(leftover.id()));
        System.out.println("Members on file: " + memberDao.findAll().size());

        Member created = memberDao.create(
                new NewMember("Ama Boateng", DEMO_EMAIL, null, LocalDate.of(2025, 3, 1)));
        System.out.println("Created:  " + created);
        System.out.println("Found by upper-case email: "
                + memberDao.findByEmail(DEMO_EMAIL.toUpperCase()).isPresent());
        expectRefusal("Register the same email again", () -> memberDao.create(
                new NewMember("Ama B.", DEMO_EMAIL.toUpperCase(), null, LocalDate.now())));

        Member renamed = new Member(created.id(), "Ama Boateng-Mensah", created.email(),
                created.companyId(), created.joinedOn());
        System.out.println("Updated:  " + memberDao.update(renamed) + " -> "
                + memberDao.findById(created.id()).orElseThrow().fullName());

        Member linda = memberDao.findByEmail("linda@owusuco.com").orElseThrow();
        expectRefusal("Delete Linda Owusu, who has bookings", () -> memberDao.delete(linda.id()));
        System.out.println("Deleted Ama Boateng-Mensah: " + memberDao.delete(created.id()));
    }

    private void runBookingDemo() {
        printHeading("Bookings");
        Member zainab = memberDao.findByEmail("zainab@sahelfoods.com").orElseThrow();
        Booking niisBooking = findNiisDisputedBooking();
        long roomA = niisBooking.resourceId();
        System.out.println("Zainab's bookings: " + bookingDao.findByMember(zainab.id()).size());

        expectRefusal("Book Room A at 2025-02-20 11:00 for Zainab (export row 45)",
                () -> bookingDao.create(new NewBooking(zainab.id(), roomA,
                        DISPUTED_HOUR, DISPUTED_HOUR.plusHours(1)), actingStaffId));
        expectRefusal("Book Room A from 09:30", () -> bookingDao.create(new NewBooking(
                zainab.id(), roomA, FREE_BOOKING_HOUR.plusMinutes(30), FREE_BOOKING_HOUR.plusHours(1)),
                actingStaffId));

        Booking booked = bookingDao.create(new NewBooking(zainab.id(), roomA,
                FREE_BOOKING_HOUR, FREE_BOOKING_HOUR.plusHours(2)), actingStaffId);
        System.out.println("Created:  " + booked);
        moveAndCancel(booked);
    }

    private void moveAndCancel(Booking booked) {
        Booking moved = new Booking(booked.id(), booked.memberId(), booked.resourceId(),
                FREE_BOOKING_HOUR.plusHours(4), FREE_BOOKING_HOUR.plusHours(5), booked.status(),
                booked.cancelledAt(), booked.createdAt());
        System.out.println("Moved to 13:00-14:00: " + bookingDao.update(moved, actingStaffId));
        System.out.println("Cancelled: " + bookingDao.cancel(booked.id(), actingStaffId)
                + ", status now " + bookingDao.findById(booked.id()).orElseThrow().status());
    }

    private Booking findNiisDisputedBooking() {
        Member nii = memberDao.findByEmail("nii@armahdigital.com").orElseThrow();
        return bookingDao.findByMember(nii.id()).stream()
                .filter(booking -> booking.startsAt().equals(DISPUTED_HOUR))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "Seed data not loaded: Nii's booking at " + DISPUTED_HOUR + " is missing"));
    }

    /** Runs an action the database must refuse, and fails loudly if it is accepted. */
    private static void expectRefusal(String action, Runnable attempt) {
        try {
            attempt.run();
        } catch (DuplicateEmailException | MemberHasHistoryException
                 | BookingConflictException | BookingRuleException refusal) {
            System.out.println(action + " -> refused: " + refusal.getMessage());
            return;
        }
        throw new IllegalStateException(action + " was accepted but should have been refused");
    }

    private static void printHeading(String title) {
        System.out.println();
        System.out.println("== " + title + " ==");
    }

}