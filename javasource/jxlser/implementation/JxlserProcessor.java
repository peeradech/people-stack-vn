package jxlser.implementation;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.jxls.builder.JxlsOutput;
import org.jxls.builder.JxlsStreaming;
import org.jxls.transform.poi.JxlsPoiTemplateFillerBuilder;

import com.mendix.core.Core;
import com.mendix.systemwideinterfaces.core.IContext;
import com.mendix.systemwideinterfaces.core.IMendixObject;
import com.mendix.systemwideinterfaces.core.meta.IMetaObject;

import jxlser.proxies.STREAMING_MODE;
import system.proxies.FileDocument;

public class JxlserProcessor {

	public void doProcessTemplate(IContext mxcontext, InputStream templateIs, FileDocument mergedXlsFile,
			STREAMING_MODE StreamingMode) throws Exception {
		try (ByteArrayOutputStream os = new ByteArrayOutputStream()) {

			Map<String, Object> params = JxlserParameterUtil.getNextParameters();
			Map<String, Object> contextParams = new HashMap<String, Object>();
			for (String key : params.keySet()) {
				Object param = params.get(key);
				if (param instanceof List) {
					List<IMendixObject> moList = (List<IMendixObject>) param;
					List<Object> proxyList = new ArrayList<Object>();
					for (IMendixObject mo : moList) {
						proxyList.add(toProxyObject(mxcontext, mo));
					}
					contextParams.put(key, proxyList);
				} else {
					contextParams.put(key, toProxyObject(mxcontext, (IMendixObject) params.get(key)));
				}
			}

			JxlsPoiTemplateFillerBuilder builder = JxlsPoiTemplateFillerBuilder.newInstance();
			if (StreamingMode == STREAMING_MODE.STREAMING_ON) {
				builder.withStreaming(JxlsStreaming.STREAMING_ON);
			} else if (StreamingMode == STREAMING_MODE.AUTO_DETECT) {
				builder.withStreaming(JxlsStreaming.AUTO_DETECT);
			}
			builder.withTemplate(templateIs) //
					.buildAndFill(contextParams, new JxlsOutputStream(os));
			Core.storeFileDocumentContent(mxcontext, mergedXlsFile.getMendixObject(),
					new ByteArrayInputStream(os.toByteArray()));

		} catch (IOException e) {
			e.printStackTrace();
		}
	}

	private static Object toProxyObject(IContext mxcontext, IMendixObject mo) throws Exception {
		if (mo == null) {
			return null;
		}

		IMetaObject meta = mo.getMetaObject();
		if (meta.getSuperObject() != null && meta.getSuperObject().getName().equals("System.Image")) {
			InputStream is = Core.getImage(mxcontext, mo, false);
			return is.readAllBytes();// Util.toByteArray(is);
		} else {
			String proxyClassName = meta.getModuleName().toLowerCase() + ".proxies."
					+ meta.getName().replace(meta.getModuleName() + ".", "");
			Class clazz = Class.forName(proxyClassName);
			Method initializeer = clazz.getDeclaredMethod("initialize", IContext.class, IMendixObject.class);
			Object proxy = initializeer.invoke(null, mxcontext, mo);
			return proxy;
		}
	}

	private class JxlsOutputStream implements JxlsOutput {
		private OutputStream os;

		public JxlsOutputStream(OutputStream os) {
			this.os = os;
		}

		@Override
		public OutputStream getOutputStream() throws IOException {
			return os;
		}
	}

}
