package edu.stusystem.mapper.identity;
import lombok.Data;
@Data public class IdentityInsertAccount { private Long id; private String businessNo,username,passwordHash,realName,role,status,email,phone; private Long studentId; private boolean mustChangePassword; }
