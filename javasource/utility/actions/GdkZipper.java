package utility.actions;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.FileOutputStream;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Enumeration;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

import org.apache.commons.io.FileUtils;
import org.apache.commons.io.IOUtils;

public class GdkZipper {

	public interface Logging {
		void log(String message, boolean isError);
	}

	private Logging Logger = null;
	private Boolean FileReady = false;
	private ZipOutputStream zipFile;
	private File tempFile;
	private FileOutputStream fileContent;

	public GdkZipper(Logging logger) {
		this.Logger = logger;
		this.FileReady = false;

		Log("Zipper initialized...");
	}

	public GdkZipper OpenZipFile(byte[] zipFileContent) throws IOException {

		this.tempFile = File.createTempFile("tmp-zipfile", "zip");
		
		this.fileContent = new FileOutputStream(this.tempFile);
		this.zipFile = new ZipOutputStream(this.fileContent);

		if ((zipFileContent != null) && (zipFileContent.length > 0)) {
			
			Log("Copying existing content...");
			
			File copyZipFile = File.createTempFile("tmp-copy-zip", "zip");
			try {
				FileUtils.writeByteArrayToFile(copyZipFile, zipFileContent);

				ZipFile copyZip = new ZipFile(copyZipFile);
				try {
					Enumeration<? extends ZipEntry> entries = copyZip.entries();
					while (entries.hasMoreElements()) {
						ZipEntry e = entries.nextElement();

						Log("Copying " + e.getName() + "...");
						
						zipFile.putNextEntry(e);
						if (!e.isDirectory()) {
							IOUtils.copy(copyZip.getInputStream(e), zipFile);
						}
						zipFile.closeEntry();
					}
					
				} finally {
					copyZip.close();
				}

			} finally {
				copyZipFile.delete();
				Log("Copy finished...");
			}
		}

		this.FileReady = true;

		return this;
	}

	public GdkZipper Add(String path, String localFilePath) throws IOException {

		File file = new File(Path.of(localFilePath).toString());
		Add(path, file);

		return this;
	}

	public GdkZipper Add(String path, File file) throws IOException {

		FileInputStream content = new FileInputStream(file);
		Add(path, content);

		return this;
	}

	public GdkZipper Add(String path, InputStream fileContent) {

		ZipEntry entry = new ZipEntry(Paths.get(path).toString());

		try {
			this.zipFile.putNextEntry(entry);

			IOUtils.copy(fileContent, this.zipFile);
			
			this.zipFile.closeEntry();
			
			Log("Added " + path + " to zip...");
			
		} catch (IOException e) {
			Log("Failed to add " + path + " to zip: " + e.getMessage(), true);
		}
		
		return this;
	}

	public FileInputStream Close() throws IOException {

		if (this.FileReady) {

			FileInputStream result = null;
			if (this.tempFile != null) {
				result = new FileInputStream(this.tempFile);
				Log("Zip closed (" + result.available() + " bytes)...");
			} else {
				Log("Zip closed...");
			}
			
			zipFile.close();
			fileContent.close();

			return result;
		}
		return null;
	}

	public void Finalize() {
		if (this.FileReady && this.tempFile != null) {
			this.tempFile.delete();
			Log("Temp file deleted...");
		}
	}

	private void Log(String message) {
	
		Log(message, false);
	}
	
	private void Log(String message, boolean isError) {

		if (this.Logger != null) {
			this.Logger.log(message, isError);
		}
	}

}
