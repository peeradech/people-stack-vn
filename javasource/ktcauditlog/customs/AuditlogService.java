package ktcauditlog.customs;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import ktcauditlog.proxies.MemberLog;

public class AuditlogService {

	public static AuditlogService auditlogService = null;
	public static Map<String, List<MemberLog>> auditlogMapping = null;

	private AuditlogService() {
	}

	public static synchronized AuditlogService getInstance() {
		if (auditlogService == null) {
			auditlogService = new AuditlogService();
			auditlogMapping = new HashMap<>();
		}
		return auditlogService;
	}

	public List<MemberLog> getObjectMembers(String objectName) {
		return auditlogMapping.get(objectName);
	}

	public void putObjectMembers(String objectName, List<MemberLog> memberLogs) {
		auditlogMapping.put(objectName, memberLogs);
	}

	public void emptyObjectMembers() {
		auditlogMapping.clear();
	}
}
