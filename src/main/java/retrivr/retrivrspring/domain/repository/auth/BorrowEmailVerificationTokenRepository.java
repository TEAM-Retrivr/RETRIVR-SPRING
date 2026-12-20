package retrivr.retrivrspring.domain.repository.auth;

import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import retrivr.retrivrspring.domain.entity.organization.BorrowEmailVerificationToken;

public interface BorrowEmailVerificationTokenRepository
        extends JpaRepository<BorrowEmailVerificationToken, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<BorrowEmailVerificationToken> findByEmail(String email);

    void deleteByEmail(String email);
}
