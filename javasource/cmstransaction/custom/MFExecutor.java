package cmstransaction.custom;

import com.mendix.core.Core;
import com.mendix.logging.ILogNode;
import com.mendix.systemwideinterfaces.MendixRuntimeException;
import com.mendix.systemwideinterfaces.connectionbus.data.IDataTable;
import com.mendix.systemwideinterfaces.core.IContext;
import com.mendix.systemwideinterfaces.core.IMendixObject;


public class MFExecutor {
	
	private static final String clazz = MFExecutor.class.getSimpleName();
	private static ILogNode logger = Core.getLogger(clazz);
	private static IContext sysContext = Core.createSystemContext();
	private static MFExecutor mFExecutor;

	public static MFExecutor getInstance() {
		if (mFExecutor == null) {
			mFExecutor = new MFExecutor();
			logger.info(MFExecutor.class.getSimpleName() + " instance has been created.");
		}
		return mFExecutor;
	}
	
	public synchronized String executeSynchronously(String paramName, IMendixObject param, String microflowName, IContext context) throws Exception {
		
		try {
			Core.microflowCall(microflowName).withParam(paramName, param).execute(context);
			context.endTransaction();
		} catch (MendixRuntimeException me) {
			return me.getMessage();
		}
		catch (Exception e) {
			return e.getMessage();
		}
		return "Success";
	}
	
	private static void releaseMxObject(IDataTable dataTable) {
		try {
			dataTable = null;
		} catch (Exception e) {
			logger.warn("Cannot release IDataTable: " + e.getMessage());
		}
	}
	
}
