package com.phonestore.bus;

import com.phonestore.dao.CustomerDAO;
import com.phonestore.dao.RoleDAO;
import com.phonestore.dao.UserDAO;
import com.phonestore.dto.CustomerDTO;
import com.phonestore.dto.UserDTO;
import com.phonestore.exception.BusinessException;
import com.phonestore.util.PermissionNames;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

public class CustomerBUS {

    private static final Pattern PHONE_PATTERN = Pattern.compile("^0\\d{9}$");
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+$");

    private final CustomerDAO customerDAO;
    private final AuthBUS authBUS;

    public CustomerBUS() {
        this(new CustomerDAO(), new AuthBUS());
    }

    public CustomerBUS(CustomerDAO customerDAO, AuthBUS authBUS) {
        this.customerDAO = customerDAO;
        this.authBUS = authBUS;
    }

    // Giữ constructor cũ tương thích với các file test hiện có
    public CustomerBUS(CustomerDAO customerDAO, UserDAO userDAO, RoleDAO roleDAO, AuthBUS authBUS) {
        this(customerDAO, authBUS);
    }

    public List<CustomerDTO> getAllCustomers() {
        authBUS.requirePermission(PermissionNames.MANAGE_CUSTOMERS);
        return customerDAO.findAll();
    }

    public CustomerDTO getCustomerById(int customerId) {
        authBUS.requirePermission(PermissionNames.MANAGE_CUSTOMERS);
        if (customerId <= 0) {
            throw new BusinessException("Mã khách hàng không hợp lệ");
        }
        return customerDAO.findById(customerId);
    }

    public CustomerDTO getCustomerByUserId(int userId) {
        authBUS.requirePermission(PermissionNames.MANAGE_CUSTOMERS);
        if (userId <= 0) {
            throw new BusinessException("Mã người dùng không hợp lệ");
        }
        return customerDAO.findByUserId(userId);
    }

    // Lấy thông tin hiển thị trực tiếp từ CustomerDTO (không cần truy vấn bảng Users)
    public UserDTO getUserOfCustomer(CustomerDTO customer) {
        if (customer == null) return null;
        UserDTO u = new UserDTO();
        u.setFullName(customer.getFullName());
        u.setPhone(customer.getPhone());
        u.setEmail(customer.getEmail());
        return u;
    }

    public List<CustomerDTO> searchCustomers(String keyword) {
        authBUS.requirePermission(PermissionNames.MANAGE_CUSTOMERS);
        if (keyword == null || keyword.isBlank()) {
            return customerDAO.findAll();
        }
        return customerDAO.search(keyword.trim());
    }

    public boolean addCustomer(CustomerDTO customer) {
        authBUS.requirePermission(PermissionNames.MANAGE_CUSTOMERS);
        validateCustomer(customer);

        if (customer.getTotalSpent() == null) {
            customer.setTotalSpent(BigDecimal.ZERO);
        }
        customer.setMembershipLevel(calculateMembershipLevel(customer.getTotalSpent()));

        if (!customerDAO.insert(customer)) {
            throw new BusinessException("Không thể thêm khách hàng vào cơ sở dữ liệu");
        }
        return true;
    }

    /** Tạo nhanh khách hàng tại quầy POS (chỉ cần Họ tên + Số điện thoại, không cần tài khoản/mật khẩu). */
    public CustomerDTO quickAddCustomer(String fullName, String phone) {
        authBUS.requirePermission(PermissionNames.PROCESS_ORDERS);
        if (fullName == null || fullName.isBlank()) {
            throw new BusinessException("Vui lòng nhập họ tên khách hàng.");
        }
        if (phone == null || !PHONE_PATTERN.matcher(phone.trim()).matches()) {
            throw new BusinessException("Số điện thoại phải gồm 10 chữ số và bắt đầu bằng 0.");
        }

        String trimmedPhone = phone.trim();
        for (CustomerDTO existing : customerDAO.findAll()) {
            if (trimmedPhone.equals(existing.getPhone())) {
                throw new BusinessException("Số điện thoại này đã tồn tại (" + existing.getFullName() + ").");
            }
        }

        CustomerDTO customer = new CustomerDTO();
        customer.setUserId(null);
        customer.setFullName(fullName.trim());
        customer.setPhone(trimmedPhone);
        customer.setEmail("");
        customer.setAddress("Tại cửa hàng");
        customer.setCity("TP. Hồ Chí Minh");
        customer.setTotalSpent(BigDecimal.ZERO);
        customer.setMembershipLevel("Bronze");

        if (!customerDAO.insert(customer)) {
            throw new BusinessException("Không thể lưu thông tin khách hàng mới.");
        }
        return customer;
    }

    /** Thêm mới khách hàng từ trang Quản lý khách hàng — lưu trực tiếp vào Customers, không tạo Users/mật khẩu. */
    public CustomerDTO addCustomerWithUserInfo(String fullName, String phone, String email,
                                               String address, String city) {
        authBUS.requirePermission(PermissionNames.MANAGE_CUSTOMERS);
        validateFullInput(null, fullName, phone, email, address, city);

        CustomerDTO customer = new CustomerDTO();
        customer.setUserId(null);
        customer.setFullName(fullName.trim());
        customer.setPhone(phone.trim());
        customer.setEmail(email == null ? "" : email.trim());
        customer.setAddress(address.trim());
        customer.setCity(city.trim());
        customer.setTotalSpent(BigDecimal.ZERO);
        customer.setMembershipLevel("Bronze");

        if (!customerDAO.insert(customer)) {
            throw new BusinessException("Không thể lưu thông tin khách hàng");
        }
        return customer;
    }

    public boolean updateCustomer(CustomerDTO customer) {
        authBUS.requirePermission(PermissionNames.MANAGE_CUSTOMERS);
        if (customer == null || customer.getCustomerId() <= 0) {
            throw new BusinessException("Mã khách hàng không hợp lệ");
        }
        validateCustomer(customer);

        if (customer.getTotalSpent() == null) {
            customer.setTotalSpent(BigDecimal.ZERO);
        }
        customer.setMembershipLevel(calculateMembershipLevel(customer.getTotalSpent()));

        if (!customerDAO.update(customer)) {
            throw new BusinessException("Cập nhật thông tin khách hàng thất bại");
        }
        return true;
    }

    public CustomerDTO updateCustomerWithUserInfo(int customerId, String fullName, String phone,
                                                  String email, String address, String city) {
        authBUS.requirePermission(PermissionNames.MANAGE_CUSTOMERS);
        CustomerDTO existing = customerDAO.findById(customerId);
        if (existing == null) {
            throw new BusinessException("Không tìm thấy khách hàng cần sửa");
        }

        validateFullInput(customerId, fullName, phone, email, address, city);

        existing.setFullName(fullName.trim());
        existing.setPhone(phone.trim());
        existing.setEmail(email == null ? "" : email.trim());
        existing.setAddress(address.trim());
        existing.setCity(city.trim());
        if (!customerDAO.update(existing)) {
            throw new BusinessException("Không thể cập nhật thông tin khách hàng");
        }
        return existing;
    }

    public boolean updateTotalSpent(int customerId, BigDecimal newTotalSpent) {
        authBUS.requirePermission(PermissionNames.MANAGE_CUSTOMERS);
        if (customerId <= 0) {
            throw new BusinessException("Mã khách hàng không hợp lệ");
        }
        if (newTotalSpent == null || newTotalSpent.compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessException("Tổng chi tiêu không được âm");
        }
        String newLevel = calculateMembershipLevel(newTotalSpent);
        return customerDAO.updateSpentAndMembership(customerId, newTotalSpent, newLevel);
    }

    public boolean deleteCustomer(int customerId) {
        authBUS.requirePermission(PermissionNames.MANAGE_CUSTOMERS);
        if (customerId <= 0) {
            throw new BusinessException("Mã khách hàng không hợp lệ");
        }
        return customerDAO.delete(customerId);
    }

    /** Chiết khấu tự động (%) theo hạng khách hàng cho máy POS. */
    public static BigDecimal getDiscountPercentByLevel(String membershipLevel) {
        if (membershipLevel == null) return BigDecimal.ZERO;
        String lv = membershipLevel.trim().toLowerCase(Locale.ROOT);
        if (lv.contains("platinum") || lv.contains("vip")) return new BigDecimal("10");
        if (lv.contains("gold") || lv.contains("vang")) return new BigDecimal("5");
        if (lv.contains("silver") || lv.contains("bac")) return new BigDecimal("2");
        return BigDecimal.ZERO; // Bronze hoặc khách vãng lai: 0%
    }

    public static String calculateMembershipLevel(BigDecimal totalSpent) {
        if (totalSpent == null) return "Bronze";
        if (totalSpent.compareTo(new BigDecimal("50000000")) >= 0) {
            return "Platinum";
        } else if (totalSpent.compareTo(new BigDecimal("25000000")) >= 0) {
            return "Gold";
        } else if (totalSpent.compareTo(new BigDecimal("10000000")) >= 0) {
            return "Silver";
        }
        return "Bronze";
    }

    private void validateCustomer(CustomerDTO c) {
        if (c == null) {
            throw new BusinessException("Thông tin khách hàng không được để trống");
        }
        if (c.getAddress() == null || c.getAddress().isBlank()) {
            throw new BusinessException("Vui lòng nhập địa chỉ");
        }
        if (c.getCity() == null || c.getCity().isBlank()) {
            throw new BusinessException("Vui lòng nhập thành phố");
        }
        c.setAddress(c.getAddress().trim());
        c.setCity(c.getCity().trim());
    }

    private void validateFullInput(Integer currentCustomerId, String fullName, String phone,
                                   String email, String address, String city) {
        if (fullName == null || fullName.isBlank()) {
            throw new BusinessException("Vui lòng nhập họ tên.");
        }
        if (phone == null || !PHONE_PATTERN.matcher(phone.trim()).matches()) {
            throw new BusinessException("Số điện thoại phải gồm 10 chữ số và bắt đầu bằng 0.");
        }
        if (email != null && !email.isBlank() && !EMAIL_PATTERN.matcher(email.trim()).matches()) {
            throw new BusinessException("Email chưa đúng định dạng, ví dụ ten@example.com.");
        }
        if (address == null || address.isBlank()) {
            throw new BusinessException("Vui lòng nhập địa chỉ.");
        }
        if (city == null || city.isBlank()) {
            throw new BusinessException("Vui lòng nhập thành phố.");
        }

        String trimmedPhone = phone.trim();
        for (CustomerDTO existing : customerDAO.findAll()) {
            if (trimmedPhone.equals(existing.getPhone())
                    && (currentCustomerId == null || existing.getCustomerId() != currentCustomerId)) {
                throw new BusinessException("Số điện thoại này đã thuộc về một khách hàng khác.");
            }
        }
    }
}