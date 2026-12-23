package cp.demo.model;

public class User {

    private String id;
    private String email;
    private String fullName;
    private String userRole;
    private String webauthnUserHandle;

    public User() {
    }

    public User(
            String id,
            String email,
            String fullName,
            String userRole,
            String webauthnUserHandle) {
        this.id = id;
        this.email = email;
        this.fullName = fullName;
        this.userRole = userRole;
        this.webauthnUserHandle = webauthnUserHandle;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getUserRole() {
        return userRole;
    }

    public void setUserRole(String userRole) {
        this.userRole = userRole;
    }

    public String getWebauthnUserHandle() {
        return webauthnUserHandle;
    }

    public void setWebauthnUserHandle(String webauthnUserHandle) {
        this.webauthnUserHandle = webauthnUserHandle;
    }
}