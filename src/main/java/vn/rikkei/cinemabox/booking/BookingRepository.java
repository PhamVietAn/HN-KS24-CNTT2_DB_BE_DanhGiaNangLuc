package vn.rikkei.cinemabox.booking;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BookingRepository extends JpaRepository<Booking, Long> {

    /** Chuyển CONFIRMED -> CANCELLED nguyên tử; trả 0 nếu vé không còn CONFIRMED. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Booking b set b.status = 'CANCELLED' where b.id = :id and b.status = 'CONFIRMED'")
    int cancelIfConfirmed(@Param("id") Long id);
}
