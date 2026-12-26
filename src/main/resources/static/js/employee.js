/**
 * Employee Management JavaScript
 */

// Initialize when DOM is ready
document.addEventListener('DOMContentLoaded', function () {
    setupEventListeners();
    setupModalReset();
});

/**
 * Setup event listeners
 */
function setupEventListeners() {
    // Client-side search filter
    const searchInput = document.getElementById('searchTable');
    if (searchInput) {
        searchInput.addEventListener('input', function () {
            const searchTerm = this.value.toLowerCase();
            const rows = document.querySelectorAll('#employeeTable tbody tr');

            rows.forEach(row => {
                const text = row.textContent.toLowerCase();
                row.style.display = text.includes(searchTerm) ? '' : 'none';
            });
        });
    }

    // Toggle Password Visibility
    const toggleEmpPasswordBtn = document.getElementById('toggleEmpPasswordBtn');
    if (toggleEmpPasswordBtn) {
        toggleEmpPasswordBtn.addEventListener('click', function () {
            const passwordInput = document.getElementById('password');
            const icon = document.getElementById('toggleEmpPasswordIcon');
            if (passwordInput && icon) {
                if (passwordInput.type === 'password') {
                    passwordInput.type = 'text';
                    icon.classList.remove('fa-eye');
                    icon.classList.add('fa-eye-slash');
                } else {
                    passwordInput.type = 'password';
                    icon.classList.remove('fa-eye-slash');
                    icon.classList.add('fa-eye');
                }
            }
        });
    }

    // Edit button click inside View Employee Modal
    const viewEditBtn = document.getElementById('viewEditBtn');
    if (viewEditBtn) {
        viewEditBtn.addEventListener('click', function () {
            const viewModalElement = document.getElementById('viewEmployeeModal');
            const empId = viewModalElement.getAttribute('data-employee-id');
            
            // Hide view modal
            const viewModal = bootstrap.Modal.getInstance(viewModalElement);
            if (viewModal) {
                viewModal.hide();
            }
            
            // Open edit modal
            if (empId) {
                editEmployee(empId);
            }
        });
    }
}

/**
 * Setup modal reset on close
 */
function setupModalReset() {
    const modal = document.getElementById('addUserModal');
    if (modal) {
        modal.addEventListener('hidden.bs.modal', function () {
            resetEmployeeForm();
        });
    }
}

/**
 * Change page size
 */
function changePageSize(size) {
    window.location.href = '/NRS/employee?page=0&size=' + size + '&sortBy=' + currentSortBy + '&sortDir=' + currentSortDir;
}

/**
 * Edit employee - fetch data and show modal
 */
function editEmployee(id) {
    showLoader();

    fetch('/NRS/employee/' + id)
        .then(response => {
            if (!response.ok) {
                throw new Error('Employee not found');
            }
            return response.json();
        })
        .then(res => {
            hideLoader();
            // res is now ApiResponse { success: true, message: "...", data: { employee: ..., roleId: ... } }
            if (res.success) {
                populateEditForm(res.data.employee, res.data.roleId);
            } else {
                showToast(res.message || 'Error loading employee data', 'error');
                return;
            }

            // Update modal title
            document.getElementById('employeeModalTitle').textContent = 'Edit User';

            // Show modal
            const modalElement = document.getElementById('addUserModal');
            let modal = bootstrap.Modal.getInstance(modalElement);
            if (!modal) {
                modal = new bootstrap.Modal(modalElement);
            }
            modal.show();
        })
        .catch(error => {
            hideLoader();
            console.error('Error fetching employee:', error);
            showToast('Error loading employee data', 'error');
        });
}

/**
 * Populate edit form with employee data
 */
function populateEditForm(data, roleId) {
    document.getElementById('employeeId').value = data.id || '';
    document.getElementById('firstName').value = data.firstName || '';
    document.getElementById('middleName').value = data.middleName || '';
    document.getElementById('lastName').value = data.lastName || '';
    document.getElementById('email').value = data.email || '';
    document.getElementById('phoneNo').value = data.phoneNo || '';
    document.getElementById('address').value = data.address || '';
    document.getElementById('city').value = data.city || '';
    document.getElementById('state').value = data.state || '';
    document.getElementById('branch').value = data.branch || '';

    // Clear password during edit for security
    document.getElementById('password').value = '';

    // Handle date
    if (data.dateOfJoining) {
        document.getElementById('dateOfJoining').value = data.dateOfJoining;
    }
    if (data.dateOfBirth) {
        document.getElementById('dateOfBirth').value = data.dateOfBirth;
    }

    // Handle select fields
    if (data.designationId) {
        document.getElementById('designationId').value = data.designationId;
    }
    if (roleId) {
        document.getElementById('roleId').value = roleId;
    }
    document.getElementById('empMainterId').value = data.empMainterId || '';
    if (data.empStatus !== null && data.empStatus !== undefined) {
        // Map integer back to string for select if needed
        const statusMap = {
            1: 'Active',
            2: 'Inactive',
            3: 'Under Review',
            0: 'Terminated'
        };
        document.getElementById('empStatus').value = statusMap[data.empStatus] || data.empStatus;
    }
}

/**
 * Reset employee form
 */
function resetEmployeeForm() {
    document.getElementById('employeeForm').reset();
    document.getElementById('employeeId').value = '';
    document.getElementById('employeeModalTitle').textContent = 'Add User';

    if (typeof defaultMaintainerId !== 'undefined' && defaultMaintainerId !== null) {
        const maintainerSelect = document.getElementById('empMainterId');
        if (maintainerSelect) {
            maintainerSelect.value = defaultMaintainerId;
        }
    }

    // Reset password visibility state
    const passwordInput = document.getElementById('password');
    if (passwordInput) {
        passwordInput.type = 'password';
    }
    const icon = document.getElementById('toggleEmpPasswordIcon');
    if (icon) {
        icon.classList.remove('fa-eye-slash');
        icon.classList.add('fa-eye');
    }
}

/**
 * Save employee (add or update)
 */
function saveEmployee() {
    const employeeId = document.getElementById('employeeId').value;
    const isEdit = employeeId && employeeId !== '';

    const data = {
        firstName: document.getElementById('firstName').value,
        middleName: document.getElementById('middleName').value,
        lastName: document.getElementById('lastName').value,
        email: document.getElementById('email').value,
        phoneNo: document.getElementById('phoneNo').value,
        phoneNumber: document.getElementById('phoneNo').value, // Add both for compatibility
        address: document.getElementById('address').value,
        city: document.getElementById('city').value,
        state: document.getElementById('state').value,
        branch: document.getElementById('branch').value,
        dateOfJoining: document.getElementById('dateOfJoining').value || null,
        dateOfBirth: document.getElementById('dateOfBirth').value || null,
        designationId: document.getElementById('designationId').value || null,
        roleId: document.getElementById('roleId').value || null,
        password: document.getElementById('password').value || null,
        empMainterId: document.getElementById('empMainterId').value || null,
        empStatus: document.getElementById('empStatus').value || null
    };

    // Map status string back to integer if needed
    const statusMap = {
        'Active': 1,
        'Inactive': 2,
        'Under Review': 3,
        'Terminated': 0
    };
    if (isNaN(data.empStatus) && statusMap[data.empStatus] !== undefined) {
        data.empStatus = statusMap[data.empStatus];
    } else if (data.empStatus) {
        data.empStatus = parseInt(data.empStatus);
    }

    if (!isEdit && (!data.password || data.password.trim() === '')) {
        showToast('Password is required for new registration', 'error');
        return;
    }

    if (!isEdit && !data.roleId) {
        showToast('Role is required for new registration', 'error');
        return;
    }

    showLoader();

    // For new registrations, use the registration API
    const url = isEdit ? '/NRS/employee/' + employeeId : '/NRS/registration';
    const method = 'POST'; // Registration API expects POST. Employee update expects PUT technically, but let's check.

    // Wait, registration API uses @ModelAttribute which handles both JSON and multipart.
    // EmployeeController.updateEmployeeById uses @RequestBody for JSON.

    let fetchOptions;
    if (isEdit) {
        fetchOptions = {
            method: 'PUT',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(data)
        };
    } else {
        // Registration expects multipart/form-data or parameters. registration.js used FormData.
        const formData = new FormData();
        Object.keys(data).forEach(key => {
            if (data[key] !== null) formData.append(key, data[key]);
        });
        fetchOptions = {
            method: 'POST',
            body: formData
        };
    }

    fetch(url, fetchOptions)
        .then(async response => {
            const contentType = response.headers.get("content-type");
            const isJson = contentType && contentType.indexOf("application/json") !== -1;

            if (response.ok) {
                if (isJson) return response.json();
                const text = await response.text();
                return { success: true, message: text };
            } else {
                if (isJson) return response.json().then(json => ({ success: false, ...json }));
                const text = await response.text();
                return { success: false, message: text || 'Server error occurred' };
            }
        })
        .then(result => {
            hideLoader();
            if (result.success) {
                showToast(result.message || 'Saved successfully', 'success');
                // Close modal
                const modalElement = document.getElementById('addUserModal');
                const modal = bootstrap.Modal.getInstance(modalElement);
                if (modal) modal.hide();

                setTimeout(() => location.reload(), 1000);
            } else {
                showToast(result.message || 'Failed to save employee', 'error');
            }
        })
        .catch(error => {
            hideLoader();
            console.error('Error saving employee:', error);
            showToast('Error saving employee', 'error');
        });
}

/**
 * Delete employee (soft delete - set status to Inactive)
 */
function deleteEmployee(id) {
    if (!confirm('Are you sure you want to delete this employee? This will set their status to Inactive.')) {
        return;
    }

    showLoader();

    fetch('/NRS/employee/' + id, {
        method: 'DELETE',
        headers: {
            'Content-Type': 'application/json'
        }
    })
        .then(response => response.json())
        .then(result => {
            hideLoader();
            if (result.success) {
                showToast(result.message || 'Employee deleted successfully', 'success');
                // Refresh page after short delay
                setTimeout(() => {
                    window.location.reload();
                }, 1000);
            } else {
                showToast(result.message || 'Failed to delete employee', 'error');
            }
        })
        .catch(error => {
            hideLoader();
            console.error('Error deleting employee:', error);
            showToast('Error deleting employee', 'error');
        });
}

/**
 * Show loader - uses commonUI loader
 */
function showLoader() {
    const loader = document.getElementById('pageLoader');
    if (loader) {
        loader.classList.remove('d-none');
        loader.classList.add('d-flex');
    }
}

/**
 * Hide loader - uses commonUI loader
 */
function hideLoader() {
    const loader = document.getElementById('pageLoader');
    if (loader) {
        loader.classList.remove('d-flex');
        loader.classList.add('d-none');
    }
}

/**
 * Show toast notification - uses commonUI toaster
 */
function showToast(message, type) {
    const toastElement = document.getElementById('commonToast');
    const toastMessage = document.getElementById('toastMessage');
    const toastIcon = document.getElementById('toastIcon');

    if (toastElement && toastMessage) {
        // Set message
        toastMessage.textContent = message;

        // Update styling based on type
        toastElement.classList.remove('bg-success', 'bg-danger', 'bg-warning', 'text-white');
        if (toastIcon) {
            toastIcon.classList.remove('fa-check-circle', 'fa-exclamation-circle', 'fa-exclamation-triangle');
        }

        if (type === 'success') {
            toastElement.classList.add('bg-success', 'text-white');
            if (toastIcon) toastIcon.classList.add('fa-check-circle');
        } else if (type === 'error') {
            toastElement.classList.add('bg-danger', 'text-white');
            if (toastIcon) toastIcon.classList.add('fa-exclamation-circle');
        } else if (type === 'warning') {
            toastElement.classList.add('bg-warning');
            if (toastIcon) toastIcon.classList.add('fa-exclamation-triangle');
        }

        // Show toast
        const toast = new bootstrap.Toast(toastElement);
        toast.show();
    }
}

/**
 * View employee details in a non-editable modal
 */
function viewEmployee(id) {
    showLoader();

    fetch('/NRS/employee/' + id)
        .then(response => {
            if (!response.ok) {
                throw new Error('Employee not found');
            }
            return response.json();
        })
        .then(res => {
            hideLoader();
            if (res.success) {
                const emp = res.data.employee;
                const roleId = res.data.roleId;

                // Store employee ID on the modal element for the Edit button
                document.getElementById('viewEmployeeModal').setAttribute('data-employee-id', id);

                // Get designation text
                let designationText = '-';
                const designationSelect = document.getElementById('designationId');
                if (designationSelect && emp.designationId) {
                    const option = designationSelect.querySelector(`option[value="${emp.designationId}"]`);
                    if (option) designationText = option.textContent.trim();
                }

                // Get role text
                let roleText = '-';
                const roleSelect = document.getElementById('roleId');
                if (roleSelect && roleId) {
                    const option = roleSelect.querySelector(`option[value="${roleId}"]`);
                    if (option) roleText = option.textContent.trim();
                }

                // Get maintainer text
                let maintainerText = '-';
                const maintainerSelect = document.getElementById('empMainterId');
                if (maintainerSelect && emp.empMainterId) {
                    const option = maintainerSelect.querySelector(`option[value="${emp.empMainterId}"]`);
                    if (option) maintainerText = option.textContent.trim();
                }

                // Populate modal fields
                const fullName = [emp.firstName, emp.middleName, emp.lastName]
                    .filter(s => s && s.trim() !== '')
                    .join(' ');

                document.getElementById('viewFullName').textContent = fullName || 'Unnamed Employee';
                document.getElementById('viewDesignation').textContent = designationText;

                // Set Status Badge
                const badgeContainer = document.getElementById('viewStatusBadgeContainer');
                badgeContainer.innerHTML = '';
                const statusMap = {
                    1: { text: 'Active', class: 'bg-success' },
                    2: { text: 'Inactive', class: 'bg-secondary' },
                    3: { text: 'Under Review', class: 'bg-warning text-dark' },
                    0: { text: 'Terminated', class: 'bg-danger' }
                };
                const statusInfo = statusMap[emp.empStatus] || { text: 'Unknown', class: 'bg-secondary' };
                const badge = document.createElement('span');
                badge.className = `badge ${statusInfo.class} px-3 py-2 fs-7`;
                badge.textContent = statusInfo.text;
                badgeContainer.appendChild(badge);

                // Photo handling: if no photo, show our common image
                const viewPhoto = document.getElementById('viewPhoto');
                if (emp.photo && emp.photo !== 'null' && emp.photo.trim() !== '') {
                    viewPhoto.src = emp.photo.startsWith('http') ? emp.photo : '/NRS/images/employeePhoto/' + emp.photo;
                } else {
                    viewPhoto.src = '/NRS/images/defaultUserPhoto.png';
                }

                // Populate details list
                document.getElementById('viewEmail').textContent = emp.email || '-';
                document.getElementById('viewPhone').textContent = emp.phoneNo || '-';
                
                // Address formatting
                const addrParts = [emp.address, emp.city, emp.state, emp.postalCode]
                    .filter(p => p && p.toString().trim() !== '');
                document.getElementById('viewAddress').textContent = addrParts.join(', ') || '-';

                // Dates
                document.getElementById('viewDOB').textContent = emp.dateOfBirth ? formatDate(emp.dateOfBirth) : '-';
                document.getElementById('viewDOJ').textContent = emp.dateOfJoining ? formatDate(emp.dateOfJoining) : '-';
                document.getElementById('viewQualification').textContent = emp.qualification || '-';
                document.getElementById('viewMaintainer').textContent = maintainerText;
                let branchText = emp.branch || '-';
                const branchSelect = document.getElementById('branch');
                if (emp.branch === '0') {
                    branchText = 'Ahmedabad';
                } else if (branchSelect && emp.branch) {
                    const bOption = branchSelect.querySelector(`option[value="${emp.branch}"]`);
                    if (bOption) branchText = bOption.textContent.trim();
                }
                document.getElementById('viewBranch').textContent = branchText;

                // Experience
                const exp = calculateExperience(emp.dateOfJoining, emp.previousExperience);
                document.getElementById('viewCompanyExp').textContent = exp.companyExp;
                document.getElementById('viewTotalExp').textContent = exp.totalExp;

                // Show modal
                const modalElement = document.getElementById('viewEmployeeModal');
                let modal = bootstrap.Modal.getInstance(modalElement);
                if (!modal) {
                    modal = new bootstrap.Modal(modalElement);
                }
                modal.show();
            } else {
                showToast(res.message || 'Error loading employee data', 'error');
            }
        })
        .catch(error => {
            hideLoader();
            console.error('Error fetching employee:', error);
            showToast('Error loading employee data', 'error');
        });
}

/**
 * Helper: Format date string to MM/dd/yyyy
 */
function formatDate(dateStr) {
    if (!dateStr) return '-';
    try {
        const parts = dateStr.split('-');
        if (parts.length === 3) {
            // yyyy-MM-dd
            if (parts[0].length === 4) {
                return `${parts[1]}/${parts[2]}/${parts[0]}`;
            }
        }
        const d = new Date(dateStr);
        if (isNaN(d.getTime())) return dateStr;
        const month = String(d.getMonth() + 1).padStart(2, '0');
        const day = String(d.getDate()).padStart(2, '0');
        const year = d.getFullYear();
        return `${month}/${day}/${year}`;
    } catch (e) {
        return dateStr;
    }
}

/**
 * Helper: Calculate experience on client side
 */
function calculateExperience(dateOfJoiningStr, prevExpYears) {
    const prev = prevExpYears ? parseInt(prevExpYears) : 0;
    if (!dateOfJoiningStr) {
        return {
            companyExp: '0 Years 0 Months 0 Days',
            totalExp: `${prev} Years 0 Months 0 Days`
        };
    }
    
    const joiningDate = new Date(dateOfJoiningStr);
    const today = new Date();
    
    let years = today.getFullYear() - joiningDate.getFullYear();
    let months = today.getMonth() - joiningDate.getMonth();
    let days = today.getDate() - joiningDate.getDate();
    
    if (days < 0) {
        months--;
        const prevMonth = new Date(today.getFullYear(), today.getMonth(), 0);
        days += prevMonth.getDate();
    }
    if (months < 0) {
        years--;
        months += 12;
    }
    
    const companyExp = `${years} Years ${months} Months ${days} Days`;
    const totalExp = `${years + prev} Years ${months} Months ${days} Days`;
    
    return { companyExp, totalExp };
}
