package com.adarksolutions.acapulco_indications.security;

public enum Permission {
    CATALOG_READ_DRAFTS("Consultar pruebas en borrador"),
    CATALOG_CREATE("Crear análisis, tipos y detalles"),
    CATALOG_UPDATE("Actualizar análisis, tipos y detalles"),
    CATALOG_DELETE("Eliminar análisis, tipos y detalles"),
    CATALOG_PUBLISH("Publicar u ocultar pruebas"),
    USERS_READ("Consultar usuarios, perfiles y asignaciones de roles"),
    USERS_CREATE("Crear usuarios y perfiles"),
    USERS_UPDATE("Actualizar usuarios y perfiles"),
    USERS_DELETE("Eliminar usuarios y perfiles"),
    ROLES_READ("Consultar roles y sus permisos"),
    ROLES_CREATE("Crear roles"),
    ROLES_UPDATE("Actualizar nombre y descripción de roles"),
    ROLES_DELETE("Eliminar roles"),
    USER_ROLES_MANAGE("Asignar o retirar roles de usuarios"),
    ROLES_PERMISSIONS_MANAGE("Reemplazar los permisos de un rol");

    private final String description;

    Permission(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
