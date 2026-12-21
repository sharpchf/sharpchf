package com.sharpchf.idc.common;

import java.util.Set;

public class CurrentUser {
    public long id;
    public String account;
    public String name;
    public String dept;
    public String team;
    public String scope;
    public Set<String> roles;
    public boolean priceVisible;

    public boolean has(String role) {
        return roles != null && roles.contains(role);
    }

    public boolean admin() {
        return has("ADMIN");
    }

    public boolean readOnly() {
        return roles != null && roles.size() == 1 && has("MANAGER");
    }
}
