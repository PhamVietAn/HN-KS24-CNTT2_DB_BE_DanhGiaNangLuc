package vn.rikkei.cinemabox.showtime;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ShowtimeRepository extends JpaRepository<Showtime, Long> {

    /** Trừ ghế nguyên tử: chỉ thành công (trả 1) khi còn đủ ghế; giữ khoá dòng đến hết transaction. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Showtime s set s.availableSeats = s.availableSeats - :q "
            + "where s.id = :id and s.availableSeats >= :q")
    int reserveSeats(@Param("id") Long id, @Param("q") int quantity);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Showtime s set s.availableSeats = s.availableSeats + :q where s.id = :id")
    int releaseSeats(@Param("id") Long id, @Param("q") int quantity);
}
