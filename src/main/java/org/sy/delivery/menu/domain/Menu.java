package org.sy.delivery.menu.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.sy.delivery.common.BusinessException;
import org.sy.delivery.common.ErrorCode;
import org.sy.delivery.common.entity.BaseEntity;

@Entity
@Table(name = "menus")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Menu extends BaseEntity {

    private Long storeId;

    private String name;

    private int price;

    private int stock;

    @Enumerated(EnumType.STRING)
    private MenuStatus status;

    @Version
    private Long version;

    // 새 메뉴는 판매 중으로 시작하되, 재고가 없으면 품절로 시작한다
    public Menu(Long id, Long storeId, String name, int price, int stock) {
        super(id);
        this.storeId = storeId;
        this.name = name;
        this.price = price;
        this.stock = stock;
        this.status = stock > 0 ? MenuStatus.ON_SALE : MenuStatus.SOLD_OUT;
    }

    // 이름·가격·재고를 수정한다. 재고가 0이 되면 자동으로 품절 처리한다.
    public void update(String name, int price, int stock) {
        this.name = name;
        this.price = price;
        this.stock = stock;
        if (this.stock <= 0) {
            markSoldOut();
        }
    }

    // 품절 처리
    public void markSoldOut() {
        this.status = MenuStatus.SOLD_OUT;
    }

    // 재고가 없으면 판매 중으로 바꿀 수 없다
    public void markOnSale() {
        if (this.stock <= 0) {
            throw new BusinessException(ErrorCode.MENU_OUT_OF_STOCK);
        }
        this.status = MenuStatus.ON_SALE;
    }

    // 메뉴 재고 차감
    public void decreaseStock(int quantity) {
        if (quantity <= 0) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }
        if (this.stock < quantity) {
            throw new BusinessException(ErrorCode.STOCK_NOT_ENOUGH);
        }
        this.stock = stock - quantity;
        if (this.stock <= 0) {
            markSoldOut();
        }
    }

    // 이 가게의 메뉴인지 확인한다
    public boolean belongsTo(Long storeId) {
        return this.storeId.equals(storeId);
    }

    // 취소 등으로 재고를 되돌린다.
    // (재고가 0이라 품절이었으면 다시 판매 중으로)
    public void increaseStock(int quantity) {
        // 1. quantity <= 0 이면 INVALID_INPUT
        if (quantity <= 0) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }

        // 2. stock += quantity
        this.stock = stock + quantity;

        // 3. 품절 상태였으면 판매 중으로 (markOnSale 재사용)
        if (this.status == MenuStatus.SOLD_OUT) {
            markOnSale();
        }
    }
}
