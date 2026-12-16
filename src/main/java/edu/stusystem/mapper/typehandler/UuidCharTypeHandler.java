package edu.stusystem.mapper.typehandler;

import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;
import org.apache.ibatis.type.MappedJdbcTypes;
import org.apache.ibatis.type.MappedTypes;

import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.UUID;

/** Persists domain UUID identifiers in the schema's CHAR(36) columns. */
@MappedTypes(UUID.class)
@MappedJdbcTypes(JdbcType.CHAR)
public final class UuidCharTypeHandler extends BaseTypeHandler<UUID> {
    @Override public void setNonNullParameter(PreparedStatement ps,int i,UUID value,JdbcType jdbcType) throws SQLException {
        ps.setString(i,value.toString());
    }
    @Override public UUID getNullableResult(ResultSet rs,String column) throws SQLException {
        String value=rs.getString(column); return value==null?null:UUID.fromString(value);
    }
    @Override public UUID getNullableResult(ResultSet rs,int column) throws SQLException {
        String value=rs.getString(column); return value==null?null:UUID.fromString(value);
    }
    @Override public UUID getNullableResult(CallableStatement cs,int column) throws SQLException {
        String value=cs.getString(column); return value==null?null:UUID.fromString(value);
    }
}
