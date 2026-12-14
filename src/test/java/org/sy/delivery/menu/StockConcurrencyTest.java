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
import org.sy.delivery.menu.domain.MenuStatus;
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

    @Test
    @DisplayName("낙관적 락(재시도 없음): 100명이 동시에 차감하면 충돌한 요청은 실패하고 성공한 만큼만 차감된다")
    void optimisticLockWithoutRetry() throws InterruptedException {
        int threads = 100;
        ExecutorService executor = Executors.newFixedThreadPool(32);
        CountDownLatch latch = new CountDownLatch(threads);
        AtomicInteger success = new AtomicInteger();
        AtomicInteger fail = new AtomicInteger();

        long start = System.currentTimeMillis();
        for (int i = 0; i < threads; i++) {
            executor.submit(() -> {
                try {
                    Menu menu = menuRepository.findById(menuId).orElseThrow();
                    menu.decreaseStock(1);
                    menuRepository.save(menu);
                    success.incrementAndGet();
                } catch (ObjectOptimisticLockingFailureException e) {
                    fail.incrementAndGet();   // 다른 사람이 먼저 고쳐서 버전이 안 맞음
                } finally {
                    latch.countDown();
                }
            });
        }
        latch.await();
        executor.shutdown();
        long elapsed = System.currentTimeMillis() - start;

        int remaining = menuRepository.findById(menuId).orElseThrow().getStock();
        System.out.println("[낙관적 락 - 재시도 없음] 성공 = " + success.get() + ", 실패 = " + fail.get()
                + ", 남은 재고 = " + remaining + ", 걸린 시간 = " + elapsed + "ms");

        assertThat(success.get() + fail.get()).isEqualTo(threads);
        assertThat(remaining).isEqualTo(100 - success.get());
    }

    @Test
    @DisplayName("낙관적 락 + 재시도: 100명이 동시에 차감하면 재고가 0이 된다")
    void optimisticLockWithRetry() throws InterruptedException {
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
                    fail.incrementAndGet();   // 재시도를 다 써도 실패 (STOCK_CONFLICT)
                } finally {
                    latch.countDown();
                }
            });
        }
        latch.await();
        executor.shutdown();
        long elapsed = System.currentTimeMillis() - start;

        int remaining = menuRepository.findById(menuId).orElseThrow().getStock();
        System.out.println("[낙관적 락 + 재시도] 성공 = " + success.get() + ", 실패 = " + fail.get()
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

    @Test
    @DisplayName("조건부 UPDATE로 100명이 동시에 차감하면 재고가 0이 되고 품절된다")
    void conditionalUpdate() throws InterruptedException {
        int threads = 100;
        ExecutorService executor = Executors.newFixedThreadPool(32);
        CountDownLatch latch = new CountDownLatch(threads);

        long start = System.currentTimeMillis();
        for (int i = 0; i < threads; i++) {
            executor.submit(() -> {
                try {
                    menuService.decreaseStockWithConditionalUpdate(menuId, 1);
                } finally {
                    latch.countDown();
                }
            });
        }
        latch.await();
        executor.shutdown();
        long elapsed = System.currentTimeMillis() - start;

        Menu menu = menuRepository.findById(menuId).orElseThrow();
        int remaining = menu.getStock();

        System.out.println("[조건부 UPDATE] 남은 재고 = " + remaining + ", 걸린 시간 = " + elapsed + "ms");
        assertThat(remaining).isZero();
        assertThat(menu.getStatus()).isEqualTo(MenuStatus.SOLD_OUT);
    }
}