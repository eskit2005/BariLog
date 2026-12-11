package com.barilog.entities;

/** Who may see a document in the repository. */
public enum DocumentPermission {
    /** Visible to residents of the building and its managers */
    PUBLIC,
    /** Confidential: building managers and admins only */
    MANAGER_ONLY
}
