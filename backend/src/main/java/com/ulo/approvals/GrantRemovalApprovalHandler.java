package com.ulo.approvals;

import com.ulo.auth.UserPrincipal;

public interface GrantRemovalApprovalHandler {
    void onGrantRemovalApproved(Long grantId, ApprovalRequest approvalRequest, UserPrincipal approver);

    void onGrantRemovalRejected(Long grantId, ApprovalRequest approvalRequest, UserPrincipal approver);
}
