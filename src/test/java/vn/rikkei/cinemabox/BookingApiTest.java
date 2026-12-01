package vn.rikkei.cinemabox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import vn.rikkei.cinemabox.customer.Customer;
import vn.rikkei.cinemabox.customer.CustomerRepository;
import vn.rikkei.cinemabox.showtime.Showtime;
import vn.rikkei.cinemabox.showtime.ShowtimeRepository;

/** Test API đặt vé: nghiệp vụ, hoàn tác khi thanh toán lỗi, hủy vé, đồng thời. Mỗi test tự tạo suất chiếu riêng. */
@SpringBootTest
@AutoConfigureMockMvc
class BookingApiTest {

    @Autowired MockMvc mvc;
    @Autowired ShowtimeRepository showtimes;
    @Autowired CustomerRepository customers;
    @Autowired JdbcTemplate jdbc;

    private Showtime newShowtime(long price, int seats) {
        Showtime s = new Showtime();
        s.setMovie(showtimes.findById(1L).orElseThrow().getMovie());
        s.setRoom(showtimes.findById(1L).orElseThrow().getRoom());
        s.setStartTime(LocalDateTime.of(2027, 1, 1, 10, 0));
        s.setPrice(price);
        s.setAvailableSeats(seats);
        return showtimes.saveAndFlush(s);
    }

    private Customer newCustomer(String level) {
        Customer c = new Customer();
        c.setFullName("Test " + level);
        c.setEmail(level + "-" + System.nanoTime() + "@test.vn");
        c.setMemberLevel(level);
        return customers.saveAndFlush(c);
    }

    private int seats(Long showtimeId) {
        return jdbc.queryForObject("select available_seats from showtimes where id = ?", Integer.class, showtimeId);
    }

    private int confirmed(Long showtimeId) {
        return jdbc.queryForObject(
                "select coalesce(sum(quantity),0) from bookings where showtime_id = ? and status = 'CONFIRMED'",
                Integer.class, showtimeId);
    }

    private int book(Long customerId, Long showtimeId, int qty) throws Exception {
        String body = "{\"customerId\":" + customerId + ",\"showtimeId\":" + showtimeId + ",\"quantity\":" + qty + "}";
        return mvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON).content(body))
                .andReturn().getResponse().getStatus();
    }

    @Test
    void datVeHopLe_traGheVaLuuPaymentRef() throws Exception {
        Showtime s = newShowtime(80000, 10);
        Customer c = newCustomer("STANDARD");
        mvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":" + c.getId() + ",\"showtimeId\":" + s.getId() + ",\"quantity\":2}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalAmount").value(160000))
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.paymentRef").value(org.hamcrest.Matchers.startsWith("PAY-")));
        assertThat(seats(s.getId())).isEqualTo(8);
    }

    @Test
    void khachGoldDuocGiam15PhanTram() throws Exception {
        Showtime s = newShowtime(75000, 10);
        Customer c = newCustomer("GOLD");
        // 75000 * 3 = 225000, giảm 15% = 191250
        mvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":" + c.getId() + ",\"showtimeId\":" + s.getId() + ",\"quantity\":3}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalAmount").value(191250));
    }

    @Test
    void duLieuSai_400_vaKhongTonTai_404() throws Exception {
        Showtime s = newShowtime(80000, 10);
        Customer c = newCustomer("STANDARD");
        assertThat(book(c.getId(), s.getId(), 0)).isEqualTo(400);
        assertThat(book(c.getId(), s.getId(), 9)).isEqualTo(400);
        mvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"));
        assertThat(book(999999L, s.getId(), 1)).isEqualTo(404);
        assertThat(book(c.getId(), 999999L, 1)).isEqualTo(404);
        assertThat(seats(s.getId())).isEqualTo(10);
    }

    @Test
    void khongDuGhe_409_vaDuLieuKhongDoi() throws Exception {
        Showtime s = newShowtime(80000, 2);
        Customer c = newCustomer("STANDARD");
        mvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":" + c.getId() + ",\"showtimeId\":" + s.getId() + ",\"quantity\":3}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("NOT_ENOUGH_SEATS"));
        assertThat(seats(s.getId())).isEqualTo(2);
        assertThat(confirmed(s.getId())).isZero();
    }

    @Test
    void thanhToanBiTuChoi_402_vaHoanTacSoGhe() throws Exception {
        Showtime s = newShowtime(600000, 5); // 2 vé = 1.200.000 > hạn mức 1.000.000
        Customer c = newCustomer("STANDARD");
        mvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":" + c.getId() + ",\"showtimeId\":" + s.getId() + ",\"quantity\":2}"))
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.error").value("PAYMENT_FAILED"));
        assertThat(seats(s.getId())).isEqualTo(5);
        Integer count = jdbc.queryForObject("select count(*) from bookings where showtime_id = ?", Integer.class, s.getId());
        assertThat(count).isZero();
    }

    @Test
    void huyVe_traGhe_vaHuyLanHai409() throws Exception {
        Showtime s = newShowtime(80000, 10);
        Customer c = newCustomer("STANDARD");
        String res = mvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":" + c.getId() + ",\"showtimeId\":" + s.getId() + ",\"quantity\":4}"))
                .andReturn().getResponse().getContentAsString();
        long id = Long.parseLong(res.replaceAll(".*\"id\":(\\d+).*", "$1"));
        assertThat(seats(s.getId())).isEqualTo(6);
        mvc.perform(post("/api/bookings/" + id + "/cancel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        assertThat(seats(s.getId())).isEqualTo(10);
        mvc.perform(post("/api/bookings/" + id + "/cancel"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("INVALID_STATE"));
        mvc.perform(post("/api/bookings/999999/cancel")).andExpect(status().isNotFound());
        assertThat(seats(s.getId())).isEqualTo(10);
    }

    @Test
    void datDongThoi_khongBanVuotGhe() throws Exception {
        Showtime s = newShowtime(80000, 10);
        Customer c = newCustomer("STANDARD");
        List<Integer> codes = runConcurrently(30, () -> book(c.getId(), s.getId(), 1));
        assertThat(codes.stream().filter(x -> x == 201).count()).isEqualTo(10);
        assertThat(codes.stream().filter(x -> x == 409).count()).isEqualTo(20);
        assertThat(seats(s.getId())).isZero();
        assertThat(confirmed(s.getId())).isEqualTo(10);
    }

    @Test
    void datDongThoi_luanCoDonThanhToanLoi_dungSoGhe() throws Exception {
        // Suất 1: 2 vé x 600.000 bị từ chối, 1 vé x 600.000 thành công. Trộn cả hai loại request.
        Showtime s = newShowtime(600000, 12);
        Customer c = newCustomer("STANDARD");
        List<Integer> codes = runConcurrently(24, () -> book(c.getId(), s.getId(), 1)); // 1 vé: ok
        List<Integer> failing = runConcurrently(10, () -> book(c.getId(), s.getId(), 2)); // 2 vé: 402 hoặc 409
        assertThat(codes.stream().filter(x -> x == 201).count()).isEqualTo(12);
        assertThat(failing).allMatch(x -> x == 402 || x == 409);
        assertThat(seats(s.getId()) + confirmed(s.getId())).isEqualTo(12);
        assertThat(seats(s.getId())).isGreaterThanOrEqualTo(0);
    }

    @Test
    void chiTietVe_vaVe404() throws Exception {
        mvc.perform(get("/api/bookings/1")).andExpect(status().isOk())
                .andExpect(jsonPath("$.movieTitle").exists())
                .andExpect(jsonPath("$.startTime").value(org.hamcrest.Matchers.matchesPattern(
                        "\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}")));
        mvc.perform(get("/api/bookings/99999")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

    private List<Integer> runConcurrently(int n, Callable<Integer> task) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(n);
        try {
            List<Future<Integer>> futures = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                futures.add(pool.submit(task));
            }
            List<Integer> out = new ArrayList<>();
            for (Future<Integer> f : futures) {
                out.add(f.get());
            }
            return out;
        } finally {
            pool.shutdown();
        }
    }
}
