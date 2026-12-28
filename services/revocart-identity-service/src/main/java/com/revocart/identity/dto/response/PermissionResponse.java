package com.revocart.identity.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * A single entry in the permission catalogue.
 *
 * <p>Multiple constructors and accessors are provided so callers and tests can
 * use either record-style ({@code code()}) or JavaBean-style ({@code getCode()})
 * access, and can construct the object with the subset of fields they have.</p>
 */
@Schema(description = "Permission catalogue entry.")
public class PermissionResponse {

    @Schema(description = "Permission code.")
    private final String code;

    @Schema(description = "Permission display name.")
    private final String name;

    @Schema(description = "Module scope of the permission.")
    private final String moduleScope;

    @Schema(description = "Permission description.")
    private final String description;

    public PermissionResponse(String code) {
        this(code, null, null, null);
    }

    public PermissionResponse(String code, String description) {
        this(code, null, null, description);
    }

    public PermissionResponse(String code, String name, String description) {
        this(code, name, null, description);
    }

    public PermissionResponse(String code, String moduleScope, String description, boolean moduleScopeFlag) {
        this(code, null, moduleScope, description);
    }

    public PermissionResponse(String code, String name, String moduleScope, String description) {
        this.code = code;
        this.name = name == null ? description : name;
        this.moduleScope = moduleScope;
        this.description = description;
    }

    public String code() {
        return code;
    }

    public String name() {
        return name;
    }

    public String moduleScope() {
        return moduleScope;
    }

    public String description() {
        return description;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public String getModuleScope() {
        return moduleScope;
    }

    public String getDescription() {
        return description;
    }
}
