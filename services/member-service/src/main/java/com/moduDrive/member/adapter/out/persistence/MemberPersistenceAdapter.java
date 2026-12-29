package com.moduDrive.member.adapter.out.persistence;

import com.moduDrive.common.core.annotation.PersistenceAdapter;
import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.common.infrastructure.jpa.exception.ConstraintViolations;
import com.moduDrive.member.application.port.out.CheckEmailExistsPort;
import com.moduDrive.member.application.port.out.FindMemberPort;
import com.moduDrive.member.application.port.out.SignUpMemberPort;
import com.moduDrive.member.exception.MemberExceptionCase;
import com.moduDrive.member.domain.model.Member;
import com.moduDrive.member.domain.model.Member.MemberEmail;
import com.moduDrive.member.domain.model.Member.MemberId;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.List;

@RequiredArgsConstructor
@PersistenceAdapter
class MemberPersistenceAdapter implements
        SignUpMemberPort, FindMemberPort, CheckEmailExistsPort {

    private final SpringDataMemberRepository springDataMemberRepository;
    private final MemberMapper memberMapper;

    @Override
    public Member createMember(Member member) {
        MemberJpaEntity entity = new MemberJpaEntity(
                member.getName(),
                member.getEmail(),
                member.getPassword(),
                member.getRoles(),
                member.isValid()
        );

        // A concurrent sign-up can pass existsByEmail; saveAndFlush surfaces the unique violation here.
        MemberJpaEntity saved;
        try {
            saved = springDataMemberRepository.saveAndFlush(entity);
        } catch (DataIntegrityViolationException e) {
            if (isEmailConflict(e)) {
                throw new BusinessException(MemberExceptionCase.DUPLICATE_EMAIL);
            }
            throw e;
        }
        return memberMapper.mapToDomainEntity(saved);
    }

    private static boolean isEmailConflict(DataIntegrityViolationException e) {
        return ConstraintViolations.violates(e, "uk_member_email");
    }

    @Override
    public boolean existsByEmail(MemberEmail memberEmail) {
        return springDataMemberRepository.existsByEmail(memberEmail.emailValue());
    }

    @Override
    public Member findMemberByEmail(MemberEmail memberEmail) {
        MemberJpaEntity entity = springDataMemberRepository.findByEmail(memberEmail.emailValue())
                .orElseThrow(() -> new BusinessException(MemberExceptionCase.MEMBER_NOT_FOUND));

        return memberMapper.mapToDomainEntity(entity);
    }

    @Override
    public Member findMemberById(MemberId memberId) {
        MemberJpaEntity entity = springDataMemberRepository.findById(memberId.idValue())
                .orElseThrow(() -> new BusinessException(MemberExceptionCase.MEMBER_NOT_FOUND));

        return memberMapper.mapToDomainEntity(entity);
    }

    @Override
    public List<Member> findMembersByIds(List<MemberId> memberIds) {
        return springDataMemberRepository.findByIdIn(memberIds.stream().map(MemberId::idValue).toList()).stream()
                .map(memberMapper::mapToDomainEntity)
                .toList();
    }

}
