package series.custom;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Iterator;

import com.mendix.core.Core;
import com.mendix.logging.ILogNode;
import com.mendix.systemwideinterfaces.connectionbus.data.IDataRow;
import com.mendix.systemwideinterfaces.connectionbus.data.IDataTable;
import com.mendix.systemwideinterfaces.core.IContext;
import com.mendix.systemwideinterfaces.core.IMendixIdentifier;
import com.mendix.systemwideinterfaces.core.IMendixObject;

import series.proxies.Series;

public class RunningNoGenerator {
	
	private static final String clazz = RunningNoGenerator.class.getSimpleName();
	private static ILogNode logger = Core.getLogger(clazz);
	private static IContext context = Core.createSystemContext();
	private static RunningNoGenerator runningNoGenerator;

	public static RunningNoGenerator getInstance() {
		if (runningNoGenerator == null) {
			runningNoGenerator = new RunningNoGenerator();
			logger.info(RunningNoGenerator.class.getSimpleName() + " instance has been created.");
		}
		return runningNoGenerator;
	}
	
	
	
	public synchronized Long getRunningNoFromSeries(String SeriesName, String DStr) throws Exception {
		IDataTable dataTable = null;
		try {
			
			StringBuffer oqlQuery = new StringBuffer("SELECT * FROM ");
			oqlQuery.append(Series.entityName);
			oqlQuery.append(" WHERE ").append(Series.MemberNames.Name.name()).append(" = ");
			oqlQuery.append("'" + SeriesName + "'");
			oqlQuery.append(" LIMIT 1");
			dataTable = Core.retrieveOQLDataTable(context, oqlQuery.toString());
			Iterator<IDataRow> it = dataTable.iterator();
			Integer seed = 1;
			Long nextRunningNo = 0l;
			if (it.hasNext()) {
				IDataRow row = it.next();
				IMendixIdentifier mxIden = row.getValue(context, 0);
				IMendixObject seriresObj = Core.retrieveId(context, mxIden);
				Series serires_ = series.proxies.Series.initialize(context, seriresObj);
				
				if (serires_.getDatePattern(context) == null) {
					nextRunningNo = serires_.getCurrent(context) + seed;
					serires_.setCurrent(context, nextRunningNo);
				}else {
					if (serires_.getReset(context)) {
						if (serires_.getCurrentDateStr(context).equals(DStr)) {
							nextRunningNo = serires_.getCurrent(context) + seed;
						}
						else {
							nextRunningNo = Long.valueOf(1);
							serires_.setCurrentDateStr(context, DStr);
						}
						serires_.setCurrent(context, nextRunningNo);
					}
					else {
						nextRunningNo = serires_.getCurrent(context) + seed;
						serires_.setCurrent(context, nextRunningNo);
						serires_.setCurrentDateStr(context, DStr);
					}
				}
				serires_.setUpdateDate(new Date());
				Core.commit(context, serires_.getMendixObject());
				context.endTransaction();
				logger.info("Generate Transaction No: " + nextRunningNo + " from Series: "+ SeriesName);
			}
			else {
				
				int nextRunningNoTemp = 0;
				
				if(SeriesName.contains("A") || SeriesName.contains("U")) {
					nextRunningNoTemp = 99999;
				}else {
					nextRunningNoTemp = 1;
				}
				
				Series newSeries = new Series(context);
				newSeries.setName(context, SeriesName);
				nextRunningNo = Long.valueOf(nextRunningNoTemp);
				newSeries.setCurrent(context, nextRunningNo);
				newSeries.setCurrentDateStr(context, DStr);
				newSeries.setUpdateDate(new Date());
				Core.commit(context, newSeries.getMendixObject());
				context.endTransaction();
				logger.info("Generate Transaction No: " + nextRunningNo + " from Series: "+ SeriesName);
			}
			
			return nextRunningNo;
		} catch (Exception e) {
			throw e;
		} finally {
			releaseMxObject(dataTable);
		}

	}
	
	private static void releaseMxObject(IDataTable dataTable) {
		try {
			dataTable = null;
		} catch (Exception e) {
			logger.warn("Cannot release IDataTable: " + e.getMessage());
		}
	}
	
}
