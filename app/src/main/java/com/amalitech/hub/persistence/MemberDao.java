package com.amalitech.hub.persistence;

import java.util.List;
import java.util.Optional;

import com.amalitech.hub.model.Member;
import com.amalitech.hub.model.NewMember;

public interface MemberDao {

    Member create(NewMember newMember);

    Optional<Member> findById(long id);
    
    Optional<Member> findByEmail(String email);

    List<Member> findAll();

    /**
     * Replaces a member's details.
     *
     * @return false if no member has the given id
     * @throws DuplicateEmailException if the new email belongs to another member
     */
    boolean update(Member member);

    /**
     * Deletes a member who has no history.
     *
     * @return false if no member has the given id
     * @throws MemberHasHistoryException if the member has memberships, bookings or invoices
     */
    boolean delete(long id);
}
