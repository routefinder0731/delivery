package org.sy.delivery.menu;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.sy.delivery.common.id.SnowflakeIdGenerator;
import org.sy.delivery.menu.domain.Menu;
import org.sy.delivery.menu.domain.MenuRepository;
import org.sy.delivery.menu.service.MenuService;
import org.sy.delivery.menu.service.OptimisticStockFacade;
import org.sy.delivery.support.IntegrationTestSupport;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 재고 차감 동시성 테스트.
 * 조건: 재고 100, 100건 동시 차감, 스레드 풀 32, HikariCP 10
 */
@SpringBootTest
class StockConcurrencyTest extends IntegrationTestSupport {

    @Autowired
    MenuService menuService;

    @Autowired
    MenuRepository menuRepository;

    @Autowired
    SnowflakeIdGenerator idGenerator;

    Long menuId;

    @Autowired
    OptimisticStockFacade optimisticStockFacade;

    @BeforeEach
    void setUp() {
        // 재고 100인 메뉴 하나 (storeId는 FK가 없어서 아무 값이나 OK)
        Menu menu = new Menu(idGenerator.nextId(), 1L, "후라이드", 18000, 100);
        menuRepository.save(menu);
        menuId = menu.getId();
    }

    @AfterEach
    void cleanUp() {
        menuRepository.deleteAllInBatch();
    }

    /*
    @Test
    @DisplayName("락 없이 100명이 동시에 차감하면 Lost Update로 재고가 0이 되지 않는다")
    void withoutLock() throws InterruptedException {
        int threads = 100;
        ExecutorService executor = Executors.newFixedThreadPool(32);
        CountDownLatch latch = new CountDownLatch(threads);

        long start = System.currentTimeMillis();
        for (int i = 0; i < threads; i++) {
            executor.submit(() -> {
                try {
                    // 락 없이 조회 → 차감 → 저장 (예전 방식)
                    Menu menu = menuRepository.findById(menuId).orElseThrow();
                    menu.decreaseStock(1);
                    menuRepository.save(menu);
                } finally {
                    latch.countDown();
                }
            });
        }
        latch.await();
        executor.shutdown();
        long elapsed = System.currentTimeMillis() - start;

        int remaining = menuRepository.findById(menuId).orElseThrow().getStock();
        System.out.println("[락 없음] 남은 재고 = " + remaining + ", 걸린 시간 = " + elapsed + "ms");
        assertThat(remaining).isGreaterThan(0);
    }
    */

    @Test
    @DisplayName("낙관적 락 + 재시도: 100명이 동시에 차감하면 재고가 0이 된다")
    void optimisticLock() throws InterruptedException {
        int threads = 100;
        ExecutorService executor = Executors.newFixedThreadPool(32);
        CountDownLatch latch = new CountDownLatch(threads);

        AtomicInteger success = new AtomicInteger();
        AtomicInteger fail = new AtomicInteger();

        long start = System.currentTimeMillis();
        for (int i = 0; i < threads; i++) {
            executor.submit(() -> {
                try {
                    optimisticStockFacade.decreaseStock(menuId, 1);
                    success.incrementAndGet();
                } catch (Exception e) {
                    fail.incrementAndGet();   // 다른 사람이 먼저 고쳐서 버전이 안 맞음
                } finally {
                    latch.countDown();
                }
            });
        }
        latch.await();
        long elapsed = System.currentTimeMillis() - start;

        int remaining = menuRepository.findById(menuId).orElseThrow().getStock();
        System.out.println("[낙관적 락] 성공 = " + success.get() + ", 실패 = " + fail.get()
                + ", 남은 재고 = " + remaining + ", 걸린 시간 = " + elapsed + "ms");

        assertThat(success.get() + fail.get()).isEqualTo(threads);
        assertThat(remaining).isEqualTo(100 - success.get());
        assertThat(remaining).isZero();
    }

    @Test
    @DisplayName("비관적 락으로 100명이 동시에 차감하면 재고가 0이 된다")
    void pessimisticLock() throws InterruptedException {
        int threads = 100;
        ExecutorService executor = Executors.newFixedThreadPool(32);
        CountDownLatch latch = new CountDownLatch(threads);

        long start = System.currentTimeMillis();
        for (int i = 0; i < threads; i++) {
            executor.submit(() -> {
                try {
                    // 실제 운영 로직 (SELECT ... FOR UPDATE)
                    menuService.decreaseStock(menuId, 1);
                } finally {
                    latch.countDown();
                }
            });
        }
        latch.await();
        executor.shutdown();
        long elapsed = System.currentTimeMillis() - start;

        int remaining = menuRepository.findById(menuId).orElseThrow().getStock();
        System.out.println("[비관적 락] 남은 재고 = " + remaining + ", 걸린 시간 = " + elapsed + "ms");
        assertThat(remaining).isZero();
    }
}