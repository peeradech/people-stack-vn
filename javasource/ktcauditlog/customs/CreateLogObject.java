package ktcauditlog.customs;

import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.TimeZone;

import org.apache.commons.lang3.StringUtils;

import com.mendix.core.Core;
import com.mendix.core.CoreException;
import com.mendix.core.objectmanagement.member.MendixObjectReference;
import com.mendix.core.objectmanagement.member.MendixObjectReferenceSet;
import com.mendix.logging.ILogNode;
import com.mendix.systemwideinterfaces.core.IContext;
import com.mendix.systemwideinterfaces.core.IMendixIdentifier;
import com.mendix.systemwideinterfaces.core.IMendixObject;
import com.mendix.systemwideinterfaces.core.IMendixObject.ObjectState;
import com.mendix.systemwideinterfaces.core.IMendixObjectMember;

import ktcauditlog.proxies.Configuration;
import ktcauditlog.proxies.Log;
import ktcauditlog.proxies.LogLine;
import ktcauditlog.proxies.MemberLog;
import ktcauditlog.proxies.MemberType;
import ktcauditlog.proxies.ObjectLog;
import ktcauditlog.proxies.TypeOfLog;

public class CreateLogObject {
	private static boolean isInitialized = false;

	protected static Boolean CreateLogObjectWithoutMemberChanges = null;
	protected static Boolean IncludeCalculatedAttributes = null;
	protected static Boolean IncludeOnlyChangedAttributes = null;
	protected static Boolean LogServerTimeZoneDateNotation = null;
	protected static String ServerTimeZone = null;
	protected static String LogLineDateFormat = null;
	protected static String LogLineDateTimeFormat = null;
	protected static ILogNode logger = Core.getLogger("Auditlog");

	private static synchronized void _initialize() {
		if (!isInitialized) {
			IContext context = Core.createSystemContext();
			IMendixObject config = Core.instantiate(context, Configuration.getType());

			CreateLogObject.CreateLogObjectWithoutMemberChanges = config.getValue(context, Configuration.MemberNames.CreateLogObjectWithoutMemberChanges.toString());
			CreateLogObject.IncludeCalculatedAttributes = config.getValue(context, Configuration.MemberNames.IncludeCalculatedAttributes.toString());
			CreateLogObject.IncludeOnlyChangedAttributes = config.getValue(context, Configuration.MemberNames.IncludeOnlyChangedAttributes.toString());
			CreateLogObject.LogLineDateFormat = config.getValue(context, Configuration.MemberNames.LogLineDateFormat.toString());
			CreateLogObject.LogLineDateTimeFormat = config.getValue(context, Configuration.MemberNames.LogLineDateTimeFormat.toString());
			CreateLogObject.LogServerTimeZoneDateNotation = config.getValue(context, Configuration.MemberNames.LogServerTimeZoneDateNotation.toString());
			CreateLogObject.ServerTimeZone = config.getValue(context, Configuration.MemberNames.ServerTimeZone.toString());

			try {
				Core.rollback(context, config);
			} catch (CoreException e) {
				e.printStackTrace();
			}
			isInitialized = true;
		}
	}

	public static IMendixObject CreateAuditLogItems(IMendixObject anyObject, IContext context, String fullName) throws CoreException {
		TypeOfLog log = TypeOfLog.Change;
		if (anyObject.isNew() || anyObject.getState() == ObjectState.INSTANTIATED || anyObject.getState() == ObjectState.AUTOCOMMITTED) {
			log = TypeOfLog.Add;
		}
		return CreateLogObject.CreateAuditLogItems(anyObject, context, log, fullName);
	}

	public static IMendixObject CreateAuditLogItems(IMendixObject anyObject, IContext context, TypeOfLog logType, String fullName) throws CoreException {
		_initialize();

		if (logger.isDebugEnabled()) {
			logger.debug("Evaluating audit log for object: " + anyObject.getType() + "(" + anyObject.getId().toLong() + "), state: " + anyObject.getState() + "/" + logType);
		}

		IMendixObject logObject = null;
		try {

			AuditlogService auditlogService = AuditlogService.getInstance();
			List<MemberLog> memberLogs = auditlogService.getObjectMembers(anyObject.getType());
			if (memberLogs == null) {
				memberLogs = MemberLog.load(context, String.format("[%s/%s/%s = '%s']", MemberLog.MemberNames.MemberLog_ObjectLog.toString(), ObjectLog.entityName,
						ObjectLog.MemberNames.EntityName.toString(), anyObject.getType()));

				auditlogService.putObjectMembers(anyObject.getType(), memberLogs);
			}

			if (memberLogs.isEmpty()) {
				logger.warn(String.format("No log configuration found for object: %s", anyObject.getType()));
				return null;
			}

			/**
			 * // IContext sudoContext = context.getSession().createContext();
			 * IMendixObject userObject = null; // IUser user = null;
			 * 
			 * try { // user = context.getSession().getUser(); userObject =
			 * context.getSession().getMendixObject(); } catch (Exception e) {
			 * try { List<IMendixObject> administrators =
			 * Core.retrieveXPathQuery(Core.createSystemContext(), "//" +
			 * User.getType() + "[" + User.MemberNames.Name + "='" +
			 * Core.getConfiguration().getAdminUserName() + "']"); userObject =
			 * administrators.get(0); } catch (CoreException e1) { logger.error(
			 * "MxAdmin not found"); } }
			 */

			logObject = Core.instantiate(context, Log.getType());
			logObject.setValue(context, Log.MemberNames.LogObject.toString(), anyObject.getType());
			logObject.setValue(context, Log.MemberNames.LogType.toString(), logType.toString());
			logObject.setValue(context, Log.MemberNames.ReferenceId.toString(), String.valueOf(anyObject.getId().toLong()));
			logObject.setValue(context, Log.MemberNames.ChangeBy.toString(), fullName);

			// -- Stored log --//
			if (createLogLines(anyObject, logObject, context, logType, null, memberLogs) > 0) {
				Core.commit(context, logObject);
			} else if (CreateLogObjectWithoutMemberChanges) {
				Core.commit(context, logObject);
			} else {
				Core.delete(context, logObject);
				logObject = null;
			}

		} catch (Exception ex) {
			ex.printStackTrace();
			logger.warn(ex.getMessage());
		} finally {
			logger.info("Proceed audit log for object: " + anyObject.getType() + "(" + anyObject.getId().toLong() + "), state: " + anyObject.getState() + "/" + logType);
		}
		return logObject;
	}

	private static int createLogLines(IMendixObject inputObject, IMendixObject logObject, IContext currentContext, TypeOfLog logType, String skipAssociation,
			List<MemberLog> memberLogs) throws CoreException {

		// IContext sudoContext = Core.createSystemContext();
		boolean isNew = false;
		if (logType != TypeOfLog.Delete) { // The object is new
			if (inputObject.isNew() || inputObject.getState() == ObjectState.INSTANTIATED || inputObject.getState() == ObjectState.AUTOCOMMITTED) {
				logObject.setValue(currentContext, Log.MemberNames.LogType.toString(), TypeOfLog.Add.toString());
				isNew = true;
			}
			if(logType == TypeOfLog.Add) {
				isNew = true;
			}
		}
		
		//Keep detail of audit log when delete data
		if (logType == TypeOfLog.Delete) {
			isNew = true;
		}

		List<IMendixObject> logLineList = new ArrayList<IMendixObject>(memberLogs.size());
		IMendixObject line = null;

		for (MemberLog memberLog : memberLogs) {
			IMendixObjectMember<?> member = null;
			try {
				member = inputObject.getMember(currentContext, memberLog.getMemberName());
			} catch (Exception ex) {
				logger.warn(ex.getMessage());
			}

			if (member == null) {
				logger.warn(String.format("No member %s found for object %s", memberLog.getMemberName(), inputObject.getType()));
				continue;
			}

			if (member.getName().equals(skipAssociation))
				continue;

			if (!IncludeCalculatedAttributes && member.isVirtual())
				continue;

			line = null;
			if (member instanceof MendixObjectReference) {
				if (!member.getName().startsWith("System."))
					line = createReferenceLogLine(logObject, member, isNew, currentContext, memberLog);
			}

			else if (member instanceof MendixObjectReferenceSet) {
				line = createReferenceSetLogLine(logObject, member, isNew, currentContext, memberLog);
			} else {
				String attributeName = member.getName();
				if (!attributeName.startsWith("System.") && !attributeName.equals("changedDate") && !attributeName.equals("createdDate")) {
					line = createSingleLogLine(logObject, member, MemberType.Attribute.toString(), isNew, currentContext, memberLog, logType);
				}
			}

			if (line != null) {
				logLineList.add(line);
			}
		}

		if (logLineList.size() > 0) {
			Core.commit(currentContext, logLineList);
			return logLineList.size();
		}

		return 0;
	}
	
	private static IMendixObject createSingleLogLine(IMendixObject logObject, IMendixObjectMember<?> member, String memberType, boolean isNew, IContext context,
			MemberLog memberLog, TypeOfLog logType) throws CoreException {
		String oldValue = getValue(member, false, context), newValue = getValue(member, true, context);
		if (!IncludeOnlyChangedAttributes || !oldValue.equals(newValue) || isNew) {
			IMendixObject logLine = Core.instantiate(context, LogLine.getType());

			logLine.setValue(context, LogLine.MemberNames.Member.toString(), member.getName());
			logLine.setValue(context, LogLine.MemberNames.MemberType.toString(), memberType);
			logLine.setValue(context, LogLine.MemberNames.LogLine_Log.toString(), logObject.getId());
			logLine.setValue(context, LogLine.MemberNames.NewValue.toString(), newValue);
			logLine.setValue(context, LogLine.MemberNames.DisplayName.toString(), memberLog.getDisplayName());
			
			//Modify for keep audit log detail in old value attribute
			if (isNew) {
				if (logType == TypeOfLog.Delete) {
					logLine.setValue(context, LogLine.MemberNames.NewValue.toString(), "");
					logLine.setValue(context, LogLine.MemberNames.OldValue.toString(), oldValue);
				} else {
					
					logLine.setValue(context, LogLine.MemberNames.OldValue.toString(), "");
				}
			} else {
				logLine.setValue(context, LogLine.MemberNames.OldValue.toString(), oldValue);
			}
			
			if (!logLine.getValue(context, LogLine.MemberNames.OldValue.toString()).equals(logLine.getValue(context, LogLine.MemberNames.NewValue.toString()))) {
				logger.trace("Member: " + member.getName() + " has changed.");
				logObject.setValue(context, Log.MemberNames.NumberOfChangedMembers.toString(),
						(Integer) logObject.getValue(context, Log.MemberNames.NumberOfChangedMembers.toString()) + 1);
				return logLine;
			}
		}

		logger.trace("Skipping member: " + member.getName() + " because it has not changed.");
		return null;
	}

	private static IMendixObject createReferenceLogLine(IMendixObject logObject, IMendixObjectMember<?> member, boolean isNew, IContext context, MemberLog memberLog)
			throws CoreException {
		// get current and previous id
		IMendixIdentifier cID = (IMendixIdentifier) member.getValue(context);
		IMendixIdentifier pID = (IMendixIdentifier) member.getOriginalValue(context);
		
		// Get the values of reference objects
		String pValue = getValueFromReference(pID, context, member, memberLog);
		String newValue = getValueFromReference(cID, context, member, memberLog);

		if (!IncludeOnlyChangedAttributes || !pValue.equals(newValue) || isNew) {
			IMendixObject logLine = Core.instantiate(context, LogLine.getType());
			logLine.setValue(context, LogLine.MemberNames.Member.toString(), member.getName());
			logLine.setValue(context, LogLine.MemberNames.MemberType.toString(), MemberType.Reference.toString());
			logLine.setValue(context, LogLine.MemberNames.LogLine_Log.toString(), logObject.getId());
			logLine.setValue(context, LogLine.MemberNames.NewValue.toString(), newValue);
			logLine.setValue(context, LogLine.MemberNames.DisplayName.toString(), memberLog.getDisplayName());
			
			if (isNew) {
				logLine.setValue(context, LogLine.MemberNames.OldValue.toString(), "");
			} else {
				logLine.setValue(context, LogLine.MemberNames.OldValue.toString(), pValue);
			}

			if (!logLine.getValue(context, LogLine.MemberNames.OldValue.toString()).equals(logLine.getValue(context, LogLine.MemberNames.NewValue.toString()))) {
				logger.trace("Member: " + member.getName() + " has changed.");
				logObject.setValue(context, Log.MemberNames.NumberOfChangedMembers.toString(),
						(Integer) logObject.getValue(context, Log.MemberNames.NumberOfChangedMembers.toString()) + 1);
				return logLine;
			}
		}
		logger.trace("Skipping member: " + member.getName() + " because it has not changed.");
		return null;
	}

	@SuppressWarnings("unchecked")
	private static IMendixObject createReferenceSetLogLine(IMendixObject logObject, IMendixObjectMember<?> member, boolean isNew, IContext context, MemberLog memberLog)
			throws CoreException {
		String currentValue = "", previousValue = "";

		List<IMendixIdentifier> currentIDList = (List<IMendixIdentifier>) member.getValue(context);
		List<IMendixIdentifier> previousIDList = (List<IMendixIdentifier>) member.getOriginalValue(context);

		if (currentIDList != null && currentIDList.size() > 0) {
			for (IMendixIdentifier id : currentIDList) {
				currentValue += getValueFromReference(id, context, member, memberLog);
			}
		}

		if (previousIDList != null && previousIDList.size() > 0) {
			for (IMendixIdentifier id : previousIDList) {
				previousValue += getValueFromReference(id, context, member, memberLog);
			}
		}

		if (!IncludeOnlyChangedAttributes || !previousValue.equals(currentValue) || isNew) {
			IMendixObject logLine = Core.instantiate(context, LogLine.getType());
			logLine.setValue(context, LogLine.MemberNames.Member.toString(), member.getName());
			logLine.setValue(context, LogLine.MemberNames.MemberType.toString(), MemberType.ReferenceSet.toString());
			logLine.setValue(context, LogLine.MemberNames.LogLine_Log.toString(), logObject.getId());
			logLine.setValue(context, LogLine.MemberNames.NewValue.toString(), currentValue);
			logLine.setValue(context, LogLine.MemberNames.DisplayName.toString(), memberLog.getDisplayName());

			if (isNew) {
				logLine.setValue(context, LogLine.MemberNames.OldValue.toString(), "");
			} else {
				logLine.setValue(context, LogLine.MemberNames.OldValue.toString(), previousValue);
			}

			if (!logLine.getValue(context, LogLine.MemberNames.OldValue.toString()).equals(logLine.getValue(context, LogLine.MemberNames.NewValue.toString()))) {

				logger.trace("Member: " + member.getName() + " has changed.");
				logObject.setValue(context, Log.MemberNames.NumberOfChangedMembers.toString(),
						(Integer) logObject.getValue(context, Log.MemberNames.NumberOfChangedMembers.toString()) + 1);
				return logLine;
			}
		}

		logger.trace("Skipping member: " + member.getName() + " because it has not changed.");
		return null;
	}
	/* FIXED: Change last input param string to obj
	 * 
	 * */
	private static String getValueFromReference(IMendixIdentifier ID, IContext context, IMendixObjectMember<?> iMendixObjectMember, MemberLog memberLog) throws CoreException {
		String value = "";

		if (ID != null) {
			// Get id of previous object
			IMendixObject refObj = Core.retrieveId(context, ID);

			if (refObj != null) {
				AuditlogService auditlogService = AuditlogService.getInstance();
				String objectName = iMendixObjectMember.getName();
				List<MemberLog> memberLogs = auditlogService.getObjectMembers(objectName);
				if (memberLogs == null) {
					memberLogs = MemberLog.load(context, String.format("[%s/%s/%s = '%s']", MemberLog.MemberNames.MemberLog_ObjectLog.toString(), ObjectLog.entityName,
							ObjectLog.MemberNames.EntityName.toString(), memberLog.getChildEntity()));

					auditlogService.putObjectMembers(objectName, memberLogs);
				}

				if (memberLogs.isEmpty()) {
					logger.warn(String.format("No log configuration found for object: %s", objectName));
					return value;
				}
			
				for (MemberLog m : memberLogs) {
					IMendixObjectMember<?> member = null;
					try {
						member = refObj.getMember(context, m.getMemberName());
					} catch (Exception ex) {
						logger.warn(ex.getMessage());
					}

					if (member instanceof IMendixObjectMember) {
						String attributeName = member.getName();
						if (!attributeName.startsWith("System.") && !attributeName.equals("changedDate") && !attributeName.equals("createdDate") && !attributeName.contains(".")) {
							/*  add condition for get the values of reference objects
							 * 
							 * */
							if(memberLog.getAttributeKey().equals("")) {
								value += member.getName() + ": " + getValue(member, true, context) + "\n";
							}else {
								if(memberLog.getAttributeKey().contains(attributeName)) {
									value += member.getName() + ": " + getValue(member, true, context) + "\n";
								}
							}
						}
					}
				}
			}
		}
		return value;
	}

	private static String getValue(IMendixObjectMember<?> member, boolean fromCache, IContext context) {
		Object value = null;
		// Values from cache
		if (fromCache) {
			value = member.getValue(context);
		} else { // Values form DB
			value = member.getOriginalValue(context);
		}

		if (value != null) {
			if (value instanceof Date) {
				return parseDate((Date) value, context);
			} else if (value instanceof String) {
				return parseString((String) value);
			}
			return String.valueOf(value).trim();
		} else {
			return "";
		}
	}

	private static String parseDate(Date date, IContext context) {
		String dateOutput = "";
		if (date != null) {
			DateFormat dateFormat = new SimpleDateFormat(CreateLogObject.LogLineDateTimeFormat);
			dateFormat.setTimeZone(TimeZone.getTimeZone(CreateLogObject.ServerTimeZone));
			dateOutput = dateFormat.format(date);

			/**
			 * if (CreateLogObject.LogServerTimeZoneDateNotation) { // TimeZone
			 * zone = // TimeZone.getTimeZone(CreateLogObject.ServerTimeZone);
			 * TimeZone zone = TimeZone.getDefault();
			 * dateFormat.setTimeZone(zone); dateOutput =
			 * dateFormat.format(date) + " "; }
			 * 
			 * if (CreateLogObject.LogSessionTimeZoneDateNotation &&
			 * context.getSession() != null &&
			 * context.getSession().getTimeZone() != null) { if
			 * (!"".equals(dateOutput)) dateOutput += " / ";
			 * 
			 * TimeZone zone = context.getSession().getTimeZone();
			 * dateFormat.setTimeZone(zone); dateOutput +=
			 * dateFormat.format(date) + " (" + zone.getDisplayName() + ") "; }
			 */
		}
		return dateOutput;
	}

	private static String parseString(String value) {
		if (value == null)
			return StringUtils.EMPTY;
		else
			return value;
	}
}