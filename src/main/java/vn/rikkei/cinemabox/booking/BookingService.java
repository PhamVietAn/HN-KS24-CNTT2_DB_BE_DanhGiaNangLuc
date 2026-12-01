package vn.rikkei.cinemabox.booking;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.rikkei.cinemabox.common.InvalidStateException;
import vn.rikkei.cinemabox.common.NotEnoughSeatsException;
import vn.rikkei.cinemabox.common.ResourceNotFoundException;
import vn.rikkei.cinemabox.customer.Customer;
import vn.rikkei.cinemabox.customer.CustomerRepository;
import vn.rikkei.cinemabox.payment.PaymentGateway;
import vn.rikkei.cinemabox.showtime.Showtime;
import vn.rikkei.cinemabox.showtime.ShowtimeRepository;

@Service
@Transactional(readOnly = true)
public class BookingService {

    private final BookingRepository bookingRepository;
    private final CustomerRepository customerRepository;
    private final ShowtimeRepository showtimeRepository;
    private final PaymentGateway paymentGateway;

    public BookingService(BookingRepository bookingRepository, CustomerRepository customerRepository,
                          ShowtimeRepository showtimeRepository, PaymentGateway paymentGateway) {
        this.bookingRepository = bookingRepository;
        this.customerRepository = customerRepository;
        this.showtimeRepository = showtimeRepository;
        this.paymentGateway = paymentGateway;
    }

    public BookingDetailResponse getById(Long id) {
        Booking booking = bookingRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy vé id=" + id));
        return BookingDetailResponse.from(booking);
    }

    /**
     * Toàn bộ trong MỘT transaction: trừ ghế bằng UPDATE có điều kiện (khoá dòng suất chiếu),
     * rồi thanh toán, rồi lưu vé. Thanh toán lỗi -> exception -> rollback cả việc trừ ghế.
     */
    @Transactional
    public BookingResponse create(BookingRequest req) {
        Customer customer = customerRepository.findById(req.customerId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy khách hàng id=" + req.customerId()));
        Showtime showtime = showtimeRepository.findById(req.showtimeId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy suất chiếu id=" + req.showtimeId()));

        int qty = req.quantity();
        long total = showtime.getPrice() * qty;
        if ("GOLD".equals(customer.getMemberLevel())) {
            total = total * 85 / 100;
        }

        if (showtimeRepository.reserveSeats(showtime.getId(), qty) == 0) {
            throw new NotEnoughSeatsException("Suất chiếu không đủ ghế");
        }

        String paymentRef = paymentGateway.charge(customer.getId(), total);

        Booking booking = new Booking();
        booking.setCustomer(customer);
        booking.setShowtime(showtimeRepository.getReferenceById(showtime.getId()));
        booking.setQuantity(qty);
        booking.setTotalAmount(total);
        booking.setStatus("CONFIRMED");
        booking.setPaymentRef(paymentRef);
        return BookingResponse.from(bookingRepository.saveAndFlush(booking));
    }

    @Transactional
    public BookingResponse cancel(Long id) {
        Booking booking = bookingRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy vé id=" + id));
        int qty = booking.getQuantity();
        Long showtimeId = booking.getShowtime().getId();
        if (bookingRepository.cancelIfConfirmed(id) == 0) {
            throw new InvalidStateException("Vé id=" + id + " không ở trạng thái CONFIRMED");
        }
        showtimeRepository.releaseSeats(showtimeId, qty);
        return BookingResponse.from(bookingRepository.findById(id).orElseThrow());
    }
}
