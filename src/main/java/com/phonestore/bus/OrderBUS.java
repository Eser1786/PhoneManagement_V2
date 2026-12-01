package com.phonestore.bus;

import com.phonestore.dao.OrderDAO;
import com.phonestore.dao.ProductDAO;
import com.phonestore.dao.ProductSpecDAO;
import com.phonestore.dto.InvoiceDTO;
import com.phonestore.dto.OrderDTO;
import com.phonestore.dto.OrderDetailDTO;
import com.phonestore.dto.OrderDetailItemDTO;
import com.phonestore.dto.OrderFilter;
import com.phonestore.dto.OrderListItemDTO;
import com.phonestore.dto.ProductDTO;
import com.phonestore.dto.ProductSpecDTO;
import com.phonestore.exception.BusinessException;
import com.phonestore.exception.OutOfStockException;
import com.phonestore.util.OrderConstants;
import com.phonestore.util.PermissionNames;
import com.phonestore.util.SqlErrorMapper;
import com.phonestore.util.Validator;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class OrderBUS {

    public static final String PAYMENT_CASH = OrderConstants.PAYMENT_CASH;
    public static final String PAYMENT_TRANSFER = OrderConstants.PAYMENT_TRANSFER;
    public static final String PAYMENT_CARD = OrderConstants.PAYMENT_CARD;
    public static final List<String> PAYMENT_METHODS = OrderConstants.PAYMENT_METHODS;

    public static final String PAYMENT_STATUS_UNPAID = OrderConstants.PAYMENT_STATUS_UNPAID;
    public static final String ORDER_STATUS_PENDING = OrderConstants.ORDER_STATUS_PENDING;

    static final String SPEC_STATUS_ON_SALE = "Đang bán";

    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private static final String STALE_MESSAGE =
            "Trạng thái đơn hàng vừa bị thay đổi bởi người khác, vui lòng tải lại danh sách";

    private final OrderDAO orderDAO;
    private final ProductSpecDAO specDAO;
    private final ProductDAO productDAO;
    private final AuthBUS authBUS;

    public OrderBUS() {
        this(new OrderDAO(), new ProductSpecDAO(), new ProductDAO(), new AuthBUS());
    }

    public OrderBUS(OrderDAO orderDAO, ProductSpecDAO specDAO, ProductDAO productDAO, AuthBUS authBUS) {
        this.orderDAO = orderDAO;
        this.specDAO = specDAO;
        this.productDAO = productDAO;
        this.authBUS = authBUS;
    }

    // ================================================================ tạo đơn

    /** Tạo đơn hàng đặt trước (mặc định Chưa thanh toán / Chờ xử lý). */
    public OrderDTO createOrder(Integer customerId, Integer staffId, String paymentMethod,
                                String notes, List<OrderDetailDTO> items) {
        return createOrder(customerId, staffId, paymentMethod, notes, items, false);
    }

    /**
     * Tạo đơn hàng.
     * @param paidImmediately true khi bán trực tiếp tại quầy POS (khách đã trả tiền & nhận máy ngay).
     */
    public OrderDTO createOrder(Integer customerId, Integer staffId, String paymentMethod,
                                String notes, List<OrderDetailDTO> items, boolean paidImmediately) {
        authBUS.requirePermission(PermissionNames.PROCESS_ORDERS);

        if (items == null || items.isEmpty()) {
            throw new BusinessException("Đơn hàng phải có ít nhất một sản phẩm");
        }
        if (paymentMethod == null || !PAYMENT_METHODS.contains(paymentMethod)) {
            throw new BusinessException("Phương thức thanh toán không hợp lệ");
        }

        try {
            List<OrderDetailDTO> details = new ArrayList<>();
            Set<Integer> seenSpecs = new HashSet<>();
            BigDecimal total = BigDecimal.ZERO;

            for (OrderDetailDTO item : items) {
                OrderDetailDTO line = buildLine(item, seenSpecs);
                details.add(line);
                total = total.add(line.getSubtotal());
            }

            OrderDTO order = new OrderDTO();
            order.setCustomerId(customerId);
            order.setStaffId(staffId);
            order.setTotalAmount(total);
            order.setPaymentMethod(paymentMethod);
            if (paidImmediately) {
                order.setPaymentStatus(OrderConstants.PAYMENT_STATUS_PAID);
                order.setOrderStatus(OrderConstants.ORDER_STATUS_COMPLETED);
            } else {
                order.setPaymentStatus(OrderConstants.PAYMENT_STATUS_UNPAID);
                order.setOrderStatus(OrderConstants.ORDER_STATUS_PENDING);
            }
            order.setNotes(notes == null || notes.isBlank() ? null : notes.trim());

            order.setOrderId(orderDAO.createOrder(order, details));
            return order;

        } catch (OutOfStockException e) {
            throw new BusinessException(
                    "Có sản phẩm vừa hết hàng hoặc không đủ số lượng, vui lòng kiểm tra lại giỏ hàng", e);
        } catch (SQLIntegrityConstraintViolationException e) {
            throw new BusinessException("Khách hàng hoặc nhân viên của đơn hàng không tồn tại", e);
        } catch (SQLException e) {
            throw new BusinessException("Không thể tạo đơn hàng do lỗi cơ sở dữ liệu", e);
        }
    }

    public static BigDecimal calculateSubtotal(BigDecimal unitPrice, int quantity, BigDecimal discountPercent) {
        BigDecimal discount = discountPercent == null ? BigDecimal.ZERO : discountPercent;
        return unitPrice
                .multiply(BigDecimal.valueOf(quantity))
                .multiply(HUNDRED.subtract(discount))
                .divide(HUNDRED, 0, RoundingMode.HALF_UP);
    }

    // ================================================================ xem đơn

    public List<OrderListItemDTO> searchOrders(OrderFilter filter) {
        authBUS.requirePermission(PermissionNames.VIEW_ORDERS);

        if (filter != null) {
            if (filter.getOrderStatus() != null && !filter.getOrderStatus().isBlank()) {
                Validator.requireOneOf(filter.getOrderStatus(), "Trạng thái đơn hàng", OrderConstants.ORDER_STATUSES);
            }
            if (filter.getPaymentStatus() != null && !filter.getPaymentStatus().isBlank()) {
                Validator.requireOneOf(filter.getPaymentStatus(), "Trạng thái thanh toán", OrderConstants.PAYMENT_STATUSES);
            }
            if (filter.getFromDate() != null && filter.getToDate() != null
                    && filter.getFromDate().isAfter(filter.getToDate())) {
                throw new BusinessException("Ngày bắt đầu không được sau ngày kết thúc");
            }
        }
        try {
            return orderDAO.search(filter);
        } catch (SQLException e) {
            throw SqlErrorMapper.toBusinessException(e, "Không thể tải danh sách đơn hàng do lỗi cơ sở dữ liệu");
        }
    }

    public List<OrderListItemDTO> getOrdersByCustomer(int customerId) {
        Validator.requireSelected(customerId, "khách hàng");
        OrderFilter filter = new OrderFilter();
        filter.setCustomerId(customerId);
        return searchOrders(filter);
    }

    public OrderListItemDTO getOrder(int orderId) {
        authBUS.requirePermission(PermissionNames.VIEW_ORDERS);
        return loadOrder(orderId);
    }

    public List<OrderDetailItemDTO> getOrderItems(int orderId) {
        authBUS.requirePermission(PermissionNames.VIEW_ORDERS);
        try {
            return orderDAO.findItems(orderId);
        } catch (SQLException e) {
            throw SqlErrorMapper.toBusinessException(e, "Không thể tải chi tiết đơn hàng do lỗi cơ sở dữ liệu");
        }
    }

    public InvoiceDTO getInvoice(int orderId) {
        authBUS.requirePermission(PermissionNames.VIEW_ORDERS);
        OrderListItemDTO order = loadOrder(orderId);
        try {
            List<OrderDetailItemDTO> items = orderDAO.findItems(orderId);

            BigDecimal gross = BigDecimal.ZERO;
            for (OrderDetailItemDTO item : items) {
                gross = gross.add(item.getGrossAmount());
            }

            InvoiceDTO invoice = new InvoiceDTO();
            invoice.setOrder(order);
            invoice.setItems(items);
            invoice.setGrossTotal(gross);
            invoice.setTotalAmount(order.getTotalAmount());
            invoice.setDiscountTotal(gross.subtract(order.getTotalAmount()));
            if (order.getCustomerId() != null) {
                invoice.setCustomerAddress(orderDAO.findCustomerAddress(order.getCustomerId()));
            }
            return invoice;
        } catch (SQLException e) {
            throw SqlErrorMapper.toBusinessException(e, "Không thể tải hóa đơn do lỗi cơ sở dữ liệu");
        }
    }

    // ================================================================ đổi trạng thái

    public List<String> getNextStatuses(String currentStatus) {
        return OrderConstants.NEXT_ORDER_STATUSES.getOrDefault(currentStatus, List.of());
    }

    /**
     * Chuyển đơn sang trạng thái mới. Bắt buộc đơn phải "Đã thanh toán" mới được chuyển sang "Hoàn thành".
     */
    public void updateOrderStatus(int orderId, String newStatus) {
        authBUS.requirePermission(PermissionNames.PROCESS_ORDERS);
        Validator.requireOneOf(newStatus, "Trạng thái đơn hàng", OrderConstants.ORDER_STATUSES);

        if (OrderConstants.ORDER_STATUS_CANCELLED.equals(newStatus)) {
            cancelOrder(orderId);
            return;
        }

        OrderListItemDTO order = loadOrder(orderId);
        String current = order.getOrderStatus();
        if (!getNextStatuses(current).contains(newStatus)) {
            throw new BusinessException("Không thể chuyển đơn hàng từ \"" + current + "\" sang \"" + newStatus + "\"");
        }

        // Quy định P1: Không cho phép hoàn thành đơn hàng chưa thanh toán
        if (OrderConstants.ORDER_STATUS_COMPLETED.equals(newStatus)
                && !OrderConstants.PAYMENT_STATUS_PAID.equals(order.getPaymentStatus())) {
            throw new BusinessException("Đơn hàng chưa thanh toán, vui lòng xác nhận thu tiền trước khi hoàn thành đơn.");
        }

        try {
            if (!orderDAO.updateOrderStatus(orderId, current, newStatus)) {
                throw new BusinessException(STALE_MESSAGE);
            }
        } catch (SQLException e) {
            throw SqlErrorMapper.toBusinessException(e, "Không thể cập nhật trạng thái đơn hàng do lỗi cơ sở dữ liệu");
        }
    }

    public void markAsPaid(int orderId) {
        authBUS.requirePermission(PermissionNames.PROCESS_ORDERS);
        OrderListItemDTO order = loadOrder(orderId);

        if (OrderConstants.ORDER_STATUS_CANCELLED.equals(order.getOrderStatus())) {
            throw new BusinessException("Đơn hàng đã hủy, không thể thanh toán");
        }
        if (!OrderConstants.PAYMENT_STATUS_UNPAID.equals(order.getPaymentStatus())) {
            throw new BusinessException("Đơn hàng này đã được thanh toán");
        }
        try {
            if (!orderDAO.updatePaymentStatus(orderId, OrderConstants.PAYMENT_STATUS_UNPAID,
                    OrderConstants.PAYMENT_STATUS_PAID)) {
                throw new BusinessException(STALE_MESSAGE);
            }
        } catch (SQLException e) {
            throw SqlErrorMapper.toBusinessException(e, "Không thể cập nhật thanh toán do lỗi cơ sở dữ liệu");
        }
    }

    public void cancelOrder(int orderId) {
        authBUS.requirePermission(PermissionNames.PROCESS_ORDERS);
        OrderListItemDTO order = loadOrder(orderId);

        if (OrderConstants.ORDER_STATUS_CANCELLED.equals(order.getOrderStatus())) {
            throw new BusinessException("Đơn hàng đã được hủy trước đó");
        }
        if (OrderConstants.ORDER_STATUS_COMPLETED.equals(order.getOrderStatus())) {
            throw new BusinessException("Đơn hàng đã hoàn thành, không thể hủy");
        }
        try {
            if (!orderDAO.cancelOrder(orderId)) {
                throw new BusinessException(STALE_MESSAGE);
            }
        } catch (SQLException e) {
            throw SqlErrorMapper.toBusinessException(e, "Không thể hủy đơn hàng do lỗi cơ sở dữ liệu");
        }
    }

    // ================================================================ helpers

    private OrderListItemDTO loadOrder(int orderId) {
        try {
            OrderListItemDTO order = orderDAO.findListItemById(orderId);
            if (order == null) {
                throw new BusinessException("Không tìm thấy đơn hàng #" + orderId);
            }
            return order;
        } catch (SQLException e) {
            throw SqlErrorMapper.toBusinessException(e, "Không thể tải đơn hàng do lỗi cơ sở dữ liệu");
        }
    }

    private OrderDetailDTO buildLine(OrderDetailDTO item, Set<Integer> seenSpecs) throws SQLException {
        if (item.getQuantity() <= 0) {
            throw new BusinessException("Số lượng phải lớn hơn 0");
        }
        BigDecimal discount = item.getDiscountPercent() == null ? BigDecimal.ZERO : item.getDiscountPercent();
        if (discount.compareTo(BigDecimal.ZERO) < 0 || discount.compareTo(HUNDRED) > 0) {
            throw new BusinessException("Chiết khấu phải nằm trong khoảng từ 0 đến 100%");
        }
        if (!seenSpecs.add(item.getSpecId())) {
            throw new BusinessException("Một sản phẩm xuất hiện nhiều lần trong đơn, hãy gộp thành một dòng");
        }

        ProductSpecDTO spec = specDAO.findById(item.getSpecId());
        if (spec == null) {
            throw new BusinessException("Không tìm thấy sản phẩm (mã cấu hình " + item.getSpecId() + ")");
        }
        String label = describe(spec);
        if (!SPEC_STATUS_ON_SALE.equals(spec.getStatus())) {
            throw new BusinessException(label + " hiện không được bán (" + spec.getStatus() + ")");
        }
        if (spec.getStockQuantity() < item.getQuantity()) {
            throw new BusinessException("Không đủ hàng: " + label + " (còn " + spec.getStockQuantity()
                    + ", cần " + item.getQuantity() + ")");
        }

        OrderDetailDTO line = new OrderDetailDTO();
        line.setSpecId(spec.getSpecId());
        line.setQuantity(item.getQuantity());
        line.setUnitPrice(spec.getPrice());
        line.setDiscountPercent(discount);
        line.setSubtotal(calculateSubtotal(spec.getPrice(), item.getQuantity(), discount));
        return line;
    }

    private String describe(ProductSpecDTO spec) throws SQLException {
        ProductDTO product = productDAO.findById(spec.getProductId());
        String name = product == null ? "Sản phẩm #" + spec.getProductId() : product.getName();
        return (name + " " + nullToEmpty(spec.getStorage()) + " " + nullToEmpty(spec.getColor())).trim();
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }
}