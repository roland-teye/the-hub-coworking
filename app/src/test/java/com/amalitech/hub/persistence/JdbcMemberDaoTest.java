package com.amalitech.hub.persistence;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.amalitech.hub.model.Member;
import com.amalitech.hub.model.NewMember;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class JdbcMemberDaoTest {

    private static final NewMember AMA = new NewMember(
            "Ama Boateng", "ama.boateng@example.com", null, LocalDate.of(2025, 3, 1));
    private static final long UNKNOWN_ID = 999_999;

    private MemberDao memberDao;

    @BeforeEach
    void startFromSeedData() {
        TestDatabase.rebuild();
        memberDao = new JdbcMemberDao(TestDatabase.dataSource());
    }

    @Test
    void createdMemberCanBeReadBack() {
        Member created = memberDao.create(AMA);

        assertEquals(created, memberDao.findById(created.id()).orElseThrow());
    }

    @Test
    void createdMemberKeepsAllDetails() {
        Member created = memberDao.create(AMA);

        assertAll(
                () -> assertEquals("Ama Boateng", created.fullName()),
                () -> assertEquals("ama.boateng@example.com", created.email()),
                () -> assertNull(created.companyId()),
                () -> assertEquals(LocalDate.of(2025, 3, 1), created.joinedOn()));
    }

    @Test
    void findByEmailIgnoresLetterCase() {
        Member linda = memberDao.findByEmail("LINDA@OWUSUCO.COM").orElseThrow();

        assertEquals("Linda Owusu", linda.fullName());
    }

    @Test
    void findByIdReturnsEmptyForUnknownMember() {
        assertTrue(memberDao.findById(UNKNOWN_ID).isEmpty());
    }

    @Test
    void findAllListsEverySeededMemberByName() {
        List<Member> members = memberDao.findAll();

        assertAll(
                () -> assertEquals(8, members.size()),
                () -> assertEquals("Bright Asare", members.get(0).fullName()));
    }

    @Test
    void emailInUseInAnotherCaseIsRefused() {
        NewMember sameEmail = new NewMember(
                "Someone Else", "LINDA@owusuco.com", null, LocalDate.of(2025, 3, 1));

        assertThrows(DuplicateEmailException.class, () -> memberDao.create(sameEmail));
    }

    @Test
    void updateChangesTheStoredDetails() {
        Member created = memberDao.create(AMA);
        Member renamed = new Member(created.id(), "Ama Mensah", created.email(),
                created.companyId(), created.joinedOn());

        assertTrue(memberDao.update(renamed));
        assertEquals("Ama Mensah", memberDao.findById(created.id()).orElseThrow().fullName());
    }

    @Test
    void updateOfUnknownMemberReturnsFalse() {
        Member unknown = new Member(UNKNOWN_ID, "Nobody", "nobody@example.com", null,
                LocalDate.of(2025, 3, 1));

        assertFalse(memberDao.update(unknown));
    }

    @Test
    void updateToAnotherMembersEmailIsRefused() {
        Member created = memberDao.create(AMA);
        Member clashing = new Member(created.id(), created.fullName(), "nii@armahdigital.com",
                created.companyId(), created.joinedOn());

        assertThrows(DuplicateEmailException.class, () -> memberDao.update(clashing));
    }

    @Test
    void memberWithoutHistoryIsDeleted() {
        Member created = memberDao.create(AMA);

        assertTrue(memberDao.delete(created.id()));
        assertTrue(memberDao.findById(created.id()).isEmpty());
    }

    @Test
    void deleteOfUnknownMemberReturnsFalse() {
        assertFalse(memberDao.delete(UNKNOWN_ID));
    }

    @Test
    void memberWithBookingsCannotBeDeleted() {
        long lindaId = TestDatabase.memberId("linda@owusuco.com");

        assertThrows(MemberHasHistoryException.class, () -> memberDao.delete(lindaId));
    }
}
