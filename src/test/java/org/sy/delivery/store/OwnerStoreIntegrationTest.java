package org.sy.delivery.store;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.cache.CacheManager;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.sy.delivery.common.config.CacheConfig;
import org.sy.delivery.store.domain.StoreRepository;
import org.sy.delivery.support.IntegrationTestSupport;
import org.sy.delivery.user.domain.UserRepository;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.AssertionsForClassTypes.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * 사장님 가게 등록·목록 API를 실제 MySQL 위에서 확인한다.
 */
@SpringBootTest
@AutoConfigureMockMvc
class OwnerStoreIntegrationTest extends IntegrationTestSupport {

    private static final String STORES_URL = "/api/v1/owner/stores";

    private static final String VALID_STORE = """
            {"name":"교촌치킨 강일점","category":"CHICKEN","minOrderAmount":15000,"deliveryFee":3000}
            """;

    @Autowired
    MockMvc mockMvc;

    @Autowired
    UserRepository userRepository;

    @Autowired
    StoreRepository storeRepository;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    CacheManager cacheManager;   // org.springframework.cache.CacheManager

    @AfterEach
    void cleanUp() {
        cacheManager.getCache(CacheConfig.STORES_IN_DONG).clear();
        storeRepository.deleteAll();            // 배달 동네(컬렉션) 까지 함께 삭제
        userRepository.deleteAllInBatch();
    }

    @Test
    @DisplayName("사장님이 가게를 등록하면 201이고, 새 가게는 CLOSED 상태이며 id는 문자열이다")
    void registerSuccess() throws Exception {
        String token = loginAs("owner@delivery.com", "OWNER");

        registerStore(token, VALID_STORE)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isString())
                .andExpect(jsonPath("$.name").value("교촌치킨 강일점"))
                .andExpect(jsonPath("$.category").value("CHICKEN"))
                .andExpect(jsonPath("$.status").value("CLOSED"));
    }

    @Test
    @DisplayName("등록한 가게는 실제로 저장되어 내 가게 목록에 나온다")
    void registeredStoreAppearsInMyList() throws Exception {
        String token = loginAs("owner@delivery.com", "OWNER");
        registerStore(token, VALID_STORE).andExpect(status().isCreated());

        myStores(token)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].name").value("교촌치킨 강일점"));
    }

    @Test
    @DisplayName("내 가게 목록에는 다른 사장님의 가게가 나오지 않는다")
    void myListShowsOnlyMyStores() throws Exception {
        String ownerA = loginAs("a@delivery.com", "OWNER");
        String ownerB = loginAs("b@delivery.com", "OWNER");
        registerStore(ownerA, VALID_STORE).andExpect(status().isCreated());
        registerStore(ownerB, """
                {"name":"B피자","category":"PIZZA","minOrderAmount":20000,"deliveryFee":2000}
                """).andExpect(status().isCreated());

        myStores(ownerA)
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].name").value("교촌치킨 강일점"));
    }

    @Test
    @DisplayName("고객은 가게를 등록할 수 없다 (403)")
    void customerCannotRegister() throws Exception {
        String token = loginAs("customer@delivery.com", "CUSTOMER");

        registerStore(token, VALID_STORE)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    @DisplayName("토큰 없이 가게를 등록하면 401이다")
    void noTokenUnauthorized() throws Exception {
        mockMvc.perform(post(STORES_URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_STORE))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("최소 주문 금액이 빠지면 0원으로 저장되지 않고 400이다")
    void missingAmountIsRejected() throws Exception {
        String token = loginAs("owner@delivery.com", "OWNER");

        registerStore(token, """
                {"name":"교촌치킨 강일점","category":"CHICKEN","deliveryFee":3000}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    }

    @Test
    @DisplayName("배달비가 음수면 400이다")
    void negativeFeeIsRejected() throws Exception {
        String token = loginAs("owner@delivery.com", "OWNER");

        registerStore(token, """
                {"name":"교촌치킨 강일점","category":"CHICKEN","minOrderAmount":15000,"deliveryFee":-1}
                """)
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("없는 카테고리면 400이다")
    void unknownCategoryIsRejected() throws Exception {
        String token = loginAs("owner@delivery.com", "OWNER");

        registerStore(token, """
                {"name":"교촌치킨 강일점","category":"BAR","minOrderAmount":15000,"deliveryFee":3000}
                """)
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("본인 가게를 수정하면 200이고, 다시 조회해도 바뀐 값이 나온다")
    void updateOwnStore() throws Exception {
        String token = loginAs("owner@delivery.com", "OWNER");
        String storeId = registerAndGetId(token);

        patchJson(token, STORES_URL + "/" + storeId, """
                {"name":"교촌치킨 강동점","minOrderAmount":18000,"deliveryFee":0}
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("교촌치킨 강동점"));

        myStores(token)
                .andExpect(jsonPath("$[0].name").value("교촌치킨 강동점"))
                .andExpect(jsonPath("$[0].minOrderAmount").value(18000))
                .andExpect(jsonPath("$[0].deliveryFee").value(0));
    }

    @Test
    @DisplayName("다른 사장님의 가게는 수정할 수 없고(403), 원래 값이 그대로다")
    void cannotUpdateOthersStore() throws Exception {
        String ownerA = loginAs("a@delivery.com", "OWNER");
        String ownerB = loginAs("b@delivery.com", "OWNER");
        String storeIdOfA = registerAndGetId(ownerA);

        patchJson(ownerB, STORES_URL + "/" + storeIdOfA, """
                {"name":"뺏은 가게","minOrderAmount":1,"deliveryFee":1}
                """)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        myStores(ownerA).andExpect(jsonPath("$[0].name").value("교촌치킨 강일점"));
    }

    @Test
    @DisplayName("없는 가게를 수정하면 404 STORE_NOT_FOUND다")
    void updateUnknownStore() throws Exception {
        String token = loginAs("owner@delivery.com", "OWNER");

        patchJson(token, STORES_URL + "/999999999", """
                {"name":"없는 가게","minOrderAmount":0,"deliveryFee":0}
                """)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("STORE_NOT_FOUND"));
    }

    @Test
    @DisplayName("영업 상태를 OPEN으로 바꾸면 저장되고, 다시 CLOSED로 바꿀 수 있다")
    void changeStatus() throws Exception {
        String token = loginAs("owner@delivery.com", "OWNER");
        String storeId = registerAndGetId(token);
        String statusUrl = STORES_URL + "/" + storeId + "/status";

        patchJson(token, statusUrl, """
                {"status":"OPEN"}
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OPEN"));
        myStores(token).andExpect(jsonPath("$[0].status").value("OPEN"));

        patchJson(token, statusUrl, """
                {"status":"CLOSED"}
                """)
                .andExpect(jsonPath("$.status").value("CLOSED"));
    }

    @Test
    @DisplayName("상태 값이 빠지면 가게가 닫히지 않고 400이다")
    void missingStatusIsRejected() throws Exception {
        String token = loginAs("owner@delivery.com", "OWNER");
        String storeId = registerAndGetId(token);

        patchJson(token, STORES_URL + "/" + storeId + "/status", "{}")
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("다른 사장님의 가게 영업 상태는 바꿀 수 없다 (403)")
    void cannotChangeOthersStatus() throws Exception {
        String ownerA = loginAs("a@delivery.com", "OWNER");
        String ownerB = loginAs("b@delivery.com", "OWNER");
        String storeIdOfA = registerAndGetId(ownerA);

        patchJson(ownerB, STORES_URL + "/" + storeIdOfA + "/status", """
                {"status":"OPEN"}
                """)
                .andExpect(status().isForbidden());

        myStores(ownerA).andExpect(jsonPath("$[0].status").value("CLOSED"));
    }

    @Test
    @DisplayName("고객은 가게를 수정할 수 없다 (403)")
    void customerCannotUpdate() throws Exception {
        String owner = loginAs("owner@delivery.com", "OWNER");
        String customer = loginAs("customer@delivery.com", "CUSTOMER");
        String storeId = registerAndGetId(owner);

        patchJson(customer, STORES_URL + "/" + storeId, """
                {"name":"고객이 바꾼 이름","minOrderAmount":0,"deliveryFee":0}
                """)
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("배달 동네를 설정하면 200이고, 정렬된 목록이 응답되며 DB에도 저장된다")
    void setDeliveryAreas() throws Exception {
        String token = loginAs("owner@delivery.com", "OWNER");
        String storeId = registerAndGetId(token);

        putDeliveryAreas(token, storeId, """
                {"dongCodes":["1174010200","1174010100"]}
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.storeId").value(storeId))
                .andExpect(jsonPath("$.dongCodes[0]").value("1174010100"))
                .andExpect(jsonPath("$.dongCodes[1]").value("1174010200"));

        assertThat(countDeliveryAreaRows(storeId)).isEqualTo(2);
    }

    @Test
    @DisplayName("다시 설정하면 기존 목록에 더해지지 않고 통째로 교체된다 (PUT)")
    void replaceDeliveryAreas() throws Exception {
        String token = loginAs("owner@delivery.com", "OWNER");
        String storeId = registerAndGetId(token);
        putDeliveryAreas(token, storeId, """
                {"dongCodes":["1174010100","1174010200"]}
                """).andExpect(status().isOk());

        putDeliveryAreas(token, storeId, """
                {"dongCodes":["1174010300"]}
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dongCodes", hasSize(1)))
                .andExpect(jsonPath("$.dongCodes[0]").value("1174010300"));

        assertThat(countDeliveryAreaRows(storeId)).isEqualTo(1);
    }

    @Test
    @DisplayName("빈 목록으로 설정하면 배달 동네가 모두 지워진다")
    void clearDeliveryAreas() throws Exception {
        String token = loginAs("owner@delivery.com", "OWNER");
        String storeId = registerAndGetId(token);
        putDeliveryAreas(token, storeId, """
                {"dongCodes":["1174010100"]}
                """).andExpect(status().isOk());

        putDeliveryAreas(token, storeId, """
                {"dongCodes":[]}
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dongCodes", hasSize(0)));

        assertThat(countDeliveryAreaRows(storeId)).isZero();
    }

    @Test
    @DisplayName("같은 동네를 두 번 보내도 하나로 저장된다")
    void duplicateDongCodesAreMerged() throws Exception {
        String token = loginAs("owner@delivery.com", "OWNER");
        String storeId = registerAndGetId(token);

        putDeliveryAreas(token, storeId, """
                {"dongCodes":["1174010100","1174010100"]}
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dongCodes", hasSize(1)));

        assertThat(countDeliveryAreaRows(storeId)).isEqualTo(1);
    }

    @Test
    @DisplayName("동네 코드가 숫자 10자리가 아니거나 목록이 빠지면 400이다")
    void invalidDeliveryAreas() throws Exception {
        String token = loginAs("owner@delivery.com", "OWNER");
        String storeId = registerAndGetId(token);

        putDeliveryAreas(token, storeId, """
                {"dongCodes":["강일동"]}
                """).andExpect(status().isBadRequest());
        putDeliveryAreas(token, storeId, """
                {"dongCodes":["11740101"]}
                """).andExpect(status().isBadRequest());
        putDeliveryAreas(token, storeId, "{}").andExpect(status().isBadRequest());

        assertThat(countDeliveryAreaRows(storeId)).isZero();
    }

    @Test
    @DisplayName("다른 사장님 가게의 배달 동네는 바꿀 수 없다 (403)")
    void cannotSetOthersDeliveryAreas() throws Exception {
        String ownerA = loginAs("a@delivery.com", "OWNER");
        String ownerB = loginAs("b@delivery.com", "OWNER");
        String storeIdOfA = registerAndGetId(ownerA);

        putDeliveryAreas(ownerB, storeIdOfA, """
                {"dongCodes":["1174010100"]}
                """).andExpect(status().isForbidden());

        assertThat(countDeliveryAreaRows(storeIdOfA)).isZero();
    }

    @Test
    @DisplayName("고객은 우리 동네로 배달되는 영업 중인 가게만 본다")
    void customerSeesOpenStoresInDong() throws Exception {
        String owner = loginAs("owner@delivery.com", "OWNER");
        String customer = loginAs("customer@delivery.com", "CUSTOMER");
        createStore(owner, "강일 치킨", "CHICKEN", "1174010100", true);
        createStore(owner, "닫힌 치킨", "CHICKEN", "1174010100", false);
        createStore(owner, "다른동 치킨", "CHICKEN", "1174010200", true);

        mockMvc.perform(get(CUSTOMER_STORES_URL)
                        .param("dongCode", "1174010100")
                        .header("Authorization", "Bearer " + customer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].name").value("강일 치킨"));
    }

    @Test
    @DisplayName("카테고리를 보내면 그 카테고리만, 안 보내면 전체가 나온다")
    void filterByCategory() throws Exception {
        String owner = loginAs("owner@delivery.com", "OWNER");
        String customer = loginAs("customer@delivery.com", "CUSTOMER");
        createStore(owner, "강일 치킨", "CHICKEN", "1174010100", true);
        createStore(owner, "강일 피자", "PIZZA", "1174010100", true);

        mockMvc.perform(get(CUSTOMER_STORES_URL)
                        .param("dongCode", "1174010100")
                        .param("category", "PIZZA")
                        .header("Authorization", "Bearer " + customer))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].name").value("강일 피자"));

        mockMvc.perform(get(CUSTOMER_STORES_URL)
                        .param("dongCode", "1174010100")
                        .header("Authorization", "Bearer " + customer))
                .andExpect(jsonPath("$", hasSize(2)));
    }

    @Test
    @DisplayName("배달 동네가 여러 개인 가게도 한 번만 나온다")
    void storeWithManyDongsAppearsOnce() throws Exception {
        String owner = loginAs("owner@delivery.com", "OWNER");
        String customer = loginAs("customer@delivery.com", "CUSTOMER");
        String storeId = createStore(owner, "강일 치킨", "CHICKEN", "1174010100", true);
        putDeliveryAreas(owner, storeId, """
            {"dongCodes":["1174010100","1174010200"]}
            """).andExpect(status().isOk());

        mockMvc.perform(get(CUSTOMER_STORES_URL)
                        .param("dongCode", "1174010100")
                        .header("Authorization", "Bearer " + customer))
                .andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    @DisplayName("dongCode가 빠지면 500이 아니라 400이다")
    void missingDongCode() throws Exception {
        String customer = loginAs("customer@delivery.com", "CUSTOMER");

        mockMvc.perform(get(CUSTOMER_STORES_URL)
                        .header("Authorization", "Bearer " + customer))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    }

    @Test
    @DisplayName("없는 카테고리면 500이 아니라 400이다")
    void unknownCategoryParam() throws Exception {
        String customer = loginAs("customer@delivery.com", "CUSTOMER");

        mockMvc.perform(get(CUSTOMER_STORES_URL)
                        .param("dongCode", "1174010100")
                        .param("category", "BAR")
                        .header("Authorization", "Bearer " + customer))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    }

    @Test
    @DisplayName("가게 목록은 로그인해야 볼 수 있다 (401)")
    void customerListNeedsLogin() throws Exception {
        mockMvc.perform(get(CUSTOMER_STORES_URL).param("dongCode", "1174010100"))
                .andExpect(status().isUnauthorized());
    }

    // ---- 도우미 ----

    private String loginAs(String email, String role) throws Exception {
        mockMvc.perform(post("/api/v1/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"pass1234!","name":"테스터","role":"%s"}
                                """.formatted(email, role)))
                .andExpect(status().isCreated());

        String body = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"pass1234!"}
                                """.formatted(email)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        return JsonPath.read(body, "$.accessToken");
    }

    private ResultActions registerStore(String token, String body) throws Exception {
        return mockMvc.perform(post(STORES_URL)
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private ResultActions myStores(String token) throws Exception {
        return mockMvc.perform(get(STORES_URL)
                .header("Authorization", "Bearer " + token));
    }

    private String registerAndGetId(String token) throws Exception {
        String body = registerStore(token, VALID_STORE)
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    private ResultActions patchJson(String token, String url, String body) throws Exception {
        return mockMvc.perform(patch(url)
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private ResultActions putDeliveryAreas(String token, String storeId, String body) throws Exception {
        return mockMvc.perform(put(STORES_URL + "/" + storeId + "/delivery-areas")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private int countDeliveryAreaRows(String storeId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM store_delivery_areas WHERE store_id = ?",
                Integer.class, Long.valueOf(storeId));
    }

    private static final String CUSTOMER_STORES_URL = "/api/v1/stores";

    private String registerAndGetId(String token, String body) throws Exception {
        String response = registerStore(token, body)
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.id");
    }

    // 가게를 만들고, 배달 동네를 설정하고, 필요하면 영업을 시작한다
    private String createStore(String token, String name, String category, String dongCode, boolean open) throws Exception {
        String storeId = registerAndGetId(token, """
            {"name":"%s","category":"%s","minOrderAmount":15000,"deliveryFee":3000}
            """.formatted(name, category));
        putDeliveryAreas(token, storeId, """
            {"dongCodes":["%s"]}
            """.formatted(dongCode)).andExpect(status().isOk());
        if (open) {
            patchJson(token, STORES_URL + "/" + storeId + "/status", """
                {"status":"OPEN"}
                """).andExpect(status().isOk());
        }
        return storeId;
    }

    @Test
    @DisplayName("같은 동네 목록을 다시 조회하면 DB가 아니라 캐시에서 나온다")
    void storesInDongAreCached() throws Exception {
        String owner = loginAs("owner@delivery.com", "OWNER");
        String customer = loginAs("customer@delivery.com", "CUSTOMER");
        String storeId = createStore(owner, "강일 치킨", "CHICKEN", "1174010100", true);

        // 첫 조회: 캐시가 비어 있으니 DB에서 읽고 Redis에 저장한다
        mockMvc.perform(get(CUSTOMER_STORES_URL)
                        .param("dongCode", "1174010100")
                        .header("Authorization", "Bearer " + customer))
                .andExpect(jsonPath("$[0].name").value("강일 치킨"));

        // 서비스를 거치지 않고 DB만 직접 바꾼다 (@CacheEvict가 돌지 않음)
        jdbcTemplate.update("UPDATE stores SET name = ? WHERE id = ?",
                "몰래 바뀐 이름", Long.valueOf(storeId));

        // 두 번째 조회: 옛 이름이 나오면 DB가 아니라 캐시에서 온 것
        mockMvc.perform(get(CUSTOMER_STORES_URL)
                        .param("dongCode", "1174010100")
                        .header("Authorization", "Bearer " + customer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("강일 치킨"));
    }

    @Test
    @DisplayName("가게가 영업을 종료하면 캐시가 지워져 다음 조회에서 바로 사라진다")
    void closingStoreEvictsCache() throws Exception {
        String owner = loginAs("owner@delivery.com", "OWNER");
        String customer = loginAs("customer@delivery.com", "CUSTOMER");
        String storeId = createStore(owner, "강일 치킨", "CHICKEN", "1174010100", true);

        // 첫 조회: 1개가 보이고, 이 결과가 캐시에 저장된다
        mockMvc.perform(get(CUSTOMER_STORES_URL)
                        .param("dongCode", "1174010100")
                        .header("Authorization", "Bearer " + customer))
                .andExpect(jsonPath("$", hasSize(1)));

        // 사장님이 영업 종료 → changeStatus의 @CacheEvict가 캐시를 지운다
        patchJson(owner, STORES_URL + "/" + storeId + "/status", """
            {"status":"CLOSED"}
            """).andExpect(status().isOk());

        // 다시 조회: 캐시가 지워졌으니 DB에서 새로 읽고, 닫힌 가게는 안 나온다
        mockMvc.perform(get(CUSTOMER_STORES_URL)
                        .param("dongCode", "1174010100")
                        .header("Authorization", "Bearer " + customer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

}