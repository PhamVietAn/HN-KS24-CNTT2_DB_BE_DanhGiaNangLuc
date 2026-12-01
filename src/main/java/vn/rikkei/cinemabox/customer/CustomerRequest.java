package vn.rikkei.cinemabox.customer;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CustomerRequest(
        @NotBlank(message = "Họ tên là bắt buộc") @Size(max = 100, message = "Tối đa 100 ký tự") String fullName,
        @NotBlank(message = "Email là bắt buộc") @Email(message = "Email sai định dạng")
        @Size(max = 150, message = "Tối đa 150 ký tự") String email,
        @Pattern(regexp = "^0[0-9]{9}$", message = "Số điện thoại gồm đúng 10 chữ số, bắt đầu bằng 0") String phone,
        @Pattern(regexp = "^(STANDARD|GOLD)$", message = "Chỉ nhận STANDARD hoặc GOLD") String memberLevel) {
}
