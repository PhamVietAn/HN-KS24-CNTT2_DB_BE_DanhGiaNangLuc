package vn.rikkei.cinemabox;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class CustomerApiTest {

    @Autowired MockMvc mvc;

    private org.springframework.test.web.servlet.ResultActions create(String json) throws Exception {
        return mvc.perform(post("/api/customers").contentType(MediaType.APPLICATION_JSON).content(json));
    }

    @Test
    void taoKhachHopLe_201_macDinhStandard_vaTrungEmail409() throws Exception {
        String email = "ok" + System.nanoTime() + "@test.vn";
        String json = "{\"fullName\":\"Trần Thị Thu\",\"email\":\"" + email + "\",\"phone\":\"0912345678\"}";
        create(json).andExpect(status().isCreated())
                .andExpect(jsonPath("$.memberLevel").value("STANDARD"))
                .andExpect(jsonPath("$.createdAt").exists());
        create(json).andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("CONFLICT"));
    }

    @Test
    void duLieuSai_400_neuTungTruong() throws Exception {
        create("{\"fullName\":\"   \",\"email\":\"abc\",\"phone\":\"123\",\"memberLevel\":\"VIP\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details.length()").value(4));
    }

    @Test
    void jsonHong_400_khongPhai500() throws Exception {
        create("{khong phai json").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
    }

    @Test
    void xemChiTiet_vaKhongTonTai404() throws Exception {
        mvc.perform(get("/api/customers/1")).andExpect(status().isOk());
        mvc.perform(get("/api/customers/99999")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

    @Test
    void phanTrang_macDinh_vuotQua_vaThamSoSai() throws Exception {
        mvc.perform(get("/api/customers")).andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(5));
        mvc.perform(get("/api/customers?page=9999&size=5")).andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(0));
        mvc.perform(get("/api/customers?size=21")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/customers?size=0")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/customers?page=-1")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/customers?page=abc")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
    }
}
